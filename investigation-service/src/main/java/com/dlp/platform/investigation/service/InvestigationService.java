package com.dlp.platform.investigation.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.crypto.HashUtil;
import com.dlp.platform.common.enums.IocType;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Evidence;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventQuery;
import com.dlp.platform.common.storage.EventSearchStore;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.tenant.SecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.investigation.api.CollectEvidenceRequest;
import com.dlp.platform.investigation.api.EvidenceBundle;
import com.dlp.platform.investigation.api.HuntRequest;
import com.dlp.platform.investigation.api.HuntResult;
import com.dlp.platform.investigation.api.IntegrityResponse;
import com.dlp.platform.investigation.api.IocExpandRequest;
import com.dlp.platform.investigation.api.IocExpansion;
import com.dlp.platform.investigation.api.SearchRequest;
import com.dlp.platform.investigation.api.SearchResult;
import com.dlp.platform.investigation.api.StoreEvidenceRequest;
import com.dlp.platform.investigation.api.StoreEvidenceResponse;
import com.dlp.platform.investigation.config.InvestigationProperties;
import com.dlp.platform.investigation.repository.EvidenceStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 调查/狩猎服务（Req 9.1–9.7 / Req 15.1–15.5）。
 */
@Service
public class InvestigationService {

    private static final Logger log = LoggerFactory.getLogger(InvestigationService.class);

    private final EventSearchStore eventSearchStore;
    private final ObjectStore objectStore;
    private final EvidenceStore evidenceStore;
    private final TenantGuard guard;
    private final InvestigationProperties props;
    private final IocValidator iocValidator;
    private final SecurityAuditAlerter alerter;
    private final GraphStore graphStore;

    public InvestigationService(EventSearchStore eventSearchStore, ObjectStore objectStore, EvidenceStore evidenceStore,
                                 TenantGuard guard, InvestigationProperties props, IocValidator iocValidator,
                                 SecurityAuditAlerter alerter, GraphStore graphStore) {
        this.eventSearchStore = eventSearchStore;
        this.objectStore = objectStore;
        this.evidenceStore = evidenceStore;
        this.guard = guard;
        this.props = props;
        this.iocValidator = iocValidator;
        this.alerter = alerter;
        this.graphStore = graphStore;
    }

    /** 统一搜索（Req 9.1/9.2/9.3）。 */
    public SearchResult unifiedSearch(SearchRequest req) {
        String tenantId = guard.currentTenantId();
        // Req 9.1/9.3：查询长度 1-1024；空/null 拒绝（消除 NPE）
        if (req.query() == null || req.query().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "查询文本不能为空");
        }
        int len = req.query().length();
        if (len > props.maxQueryLength()) {
            throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE,
                    "查询字符串长度超过上限：" + len + " > " + props.maxQueryLength());
        }
        validateTimeRange(req.from(), req.to());

        Page<TelemetryEvent> page = eventSearchStore.search(tenantId,
                new EventQuery(null, req.from(), req.to(), req.query()),
                searchPage());
        return new SearchResult(page.getData(), page.getTotalCount());
    }

    /** IOC 狩猎（Req 9.4/9.5；design.md §3.9 图数据库 IOC 关联）。 */
    public HuntResult huntByIOC(HuntRequest req) {
        String tenantId = guard.currentTenantId();
        IocType type = IocType.fromCode(req.iocType()); // 未知类型抛 IAE
        if (!iocValidator.isValid(type, req.value())) {
            throw new ValidationException(ErrorCode.INVALID_PARAMETER, "IOC 格式校验失败：" + req.value());
        }
        Page<TelemetryEvent> page = eventSearchStore.search(tenantId,
                new EventQuery(null, null, null, req.value()),
                searchPage());
        // 图关联：查询 IOC 在图中的入射边，提取相邻实体（design §3.9）。图存储不可用时降级为空关联。
        List<Relationship> edges = List.of();
        try {
            edges = graphStore.neighbors(tenantId, req.value());
        } catch (Exception e) {
            log.warn("IOC 图关联失败，降级为空关联 tenantId={} ioc={}: {}", tenantId, req.value(), e.getMessage());
        }
        List<String> related = edges.stream()
                .map(r -> r.from().equals(req.value()) ? r.to() : r.from())
                .filter(id -> !id.equals(req.value()))
                .distinct()
                .toList();
        return new HuntResult(type.getCode(), req.value(), page.getTotalCount(), page.getData(), related, edges);
    }

    /**
     * IOC 多跳图扩散（design.md §3.9 图数据库 IOC 关联）：从根 IOC BFS 扩展到 depth 层。
     * 逐跳调 {@link com.dlp.platform.common.storage.GraphStore#neighbors} 扩展邻居，去重收集节点+边。
     * 图存储异常降级为仅含根的空扩散。
     */
    public IocExpansion expandIoc(IocExpandRequest req) {
        String tenantId = guard.currentTenantId();
        IocType type = IocType.fromCode(req.iocType());
        if (!iocValidator.isValid(type, req.value())) {
            throw new ValidationException(ErrorCode.INVALID_PARAMETER, "IOC 格式校验失败：" + req.value());
        }
        String root = req.value();
        int depth = Math.max(1, req.depth());
        Set<String> visited = new LinkedHashSet<>();
        visited.add(root);
        Set<String> seenEdges = new java.util.HashSet<>();
        List<Relationship> allEdges = new ArrayList<>();
        List<String> frontier = new ArrayList<>(List.of(root));
        boolean truncated = false;
        try {
            for (int hop = 0; hop < depth; hop++) {
                if (frontier.isEmpty()) {
                    break;
                }
                List<String> nextFrontier = new ArrayList<>();
                for (String node : frontier) {
                    List<Relationship> edges = graphStore.neighbors(tenantId, node);
                    for (Relationship rel : edges) {
                        String key = edgeKey(rel);
                        if (!seenEdges.add(key)) {
                            continue;  // 去重：双向遍历会从两端重访同一条边
                        }
                        allEdges.add(rel);
                        String other = rel.from().equals(node) ? rel.to() : rel.from();
                        if (visited.add(other)) {
                            nextFrontier.add(other);
                        }
                    }
                }
                frontier = nextFrontier;
            }
            // 仍有未访问的下一跳邻居 → 实际图超 depth 被截断
            if (hopReachedMore(graphStore, tenantId, frontier) && !frontier.isEmpty()) {
                truncated = true;
            }
        } catch (Exception e) {
            log.warn("IOC 多跳扩散失败，降级为仅根 tenantId={} ioc={}: {}", tenantId, root, e.getMessage());
        }
        return new IocExpansion(root, depth, new ArrayList<>(visited), allEdges, truncated);
    }

    /** 边去重键（from+to+relType+tenant，忽略 weight/observedAt）。 */
    private static String edgeKey(Relationship rel) {
        // 视为无向边：两端排序使 from→to 与 to→from 同键
        String a = rel.from(), b = rel.to();
        String lo = a.compareTo(b) <= 0 ? a : b, hi = a.compareTo(b) <= 0 ? b : a;
        return lo + "|" + hi + "|" + rel.relType() + "|" + rel.tenantId();
    }

    /** frontier 节点是否还有未访问邻居（用于判断 truncated）。 */
    private boolean hopReachedMore(com.dlp.platform.common.storage.GraphStore store,
                                  String tenantId, List<String> frontier) {
        for (String node : frontier) {
            try {
                if (!store.neighbors(tenantId, node).isEmpty()) {
                    return true;
                }
            } catch (Exception ignored) {
                // ignore
            }
        }
        return false;
    }

    /** 证据收集（Req 9.6/9.7）。 */
    public EvidenceBundle collectEvidence(CollectEvidenceRequest req) {
        String tenantId = guard.currentTenantId();
        if (req.refs().size() > props.maxEvidenceRefs()) {
            throw new ValidationException(ErrorCode.BATCH_SIZE_EXCEEDED,
                    "证据引用数超上限：" + req.refs().size() + " > " + props.maxEvidenceRefs());
        }
        if (evidenceStore.findByCase(tenantId, req.caseId()).isEmpty()) {
            throw new BusinessRuleException(ErrorCode.NOT_FOUND, "案件不存在：" + req.caseId());
        }
        List<Evidence> found = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String ref : req.refs()) {
            evidenceStore.findById(tenantId, ref).ifPresentOrElse(found::add, () -> missing.add(ref));
        }
        if (!missing.isEmpty()) {
            throw new BusinessRuleException(ErrorCode.NOT_FOUND, "无法解析的证据引用：" + missing);
        }
        return new EvidenceBundle(req.caseId(), found);
    }

    /** 证据存入：写对象存储 → 计算 SHA-256 → 登记 → WORM 锁定（Req 15.1/15.5）。 */
    public StoreEvidenceResponse storeEvidence(StoreEvidenceRequest req) {
        String tenantId = guard.currentTenantId();
        byte[] content = req.content().getBytes(StandardCharsets.UTF_8);
        String evidenceId = UUID.randomUUID().toString();
        String objectRef = objectStore.put(tenantId, "ev-" + evidenceId, content);
        try {
            String hash = HashUtil.sha256Hex(content);
            Evidence evidence = new Evidence(evidenceId, req.caseId(), tenantId, objectRef, hash,
                    true, Instant.now().plusSeconds(props.evidenceRetentionDays() * 86400L));
            evidenceStore.put(evidence);
            return new StoreEvidenceResponse(evidenceId, objectRef, hash);
        } catch (Exception e) {
            // 哈希登记失败：保留已上传原始数据，不标记为可用（Req 15.5）
            log.error("证据哈希登记失败 evidenceId={}", evidenceId, e);
            throw new BusinessRuleException(ErrorCode.STORAGE_UNAVAILABLE, "证据哈希登记失败：" + e.getMessage());
        }
    }

    /** 证据完整性校验（Req 15.2/15.3）。 */
    public IntegrityResponse verifyIntegrity(String evidenceId) {
        String tenantId = guard.currentTenantId();
        Evidence evidence = evidenceStore.findById(tenantId, evidenceId)
                .orElseThrow(() -> new NotFoundException("证据不存在：" + evidenceId));
        byte[] raw = objectStore.get(evidence.objectRef());
        if (raw == null) {
            throw new NotFoundException("证据对象不可用：" + evidence.objectRef());
        }
        String recomputed = HashUtil.sha256Hex(raw);
        if (recomputed.equals(evidence.hash())) {
            return new IntegrityResponse(evidenceId, true, evidence.hash(), recomputed);
        }
        evidenceStore.markCompromised(tenantId, evidenceId);
        alerter.alertPersistenceFailure(tenantId, evidenceId, "证据完整性受损");
        log.warn("证据完整性受损 evidenceId={} registered={} recomputed={}", evidenceId, evidence.hash(), recomputed);
        return new IntegrityResponse(evidenceId, false, evidence.hash(), recomputed);
    }

    /** WORM 锁定期内拒绝删除/修改（Req 15.4）。 */
    public void deleteEvidence(String evidenceId) {
        String tenantId = guard.currentTenantId();
        Evidence evidence = evidenceStore.findById(tenantId, evidenceId)
                .orElseThrow(() -> new NotFoundException("证据不存在：" + evidenceId));
        boolean locked = evidence.wormLocked()
                && (evidence.retentionExpiry() == null || Instant.now().isBefore(evidence.retentionExpiry()));
        if (locked) {
            throw new BusinessRuleException(ErrorCode.STATE_TRANSITION_ILLEGAL,
                    "证据处于 WORM 锁定期，拒绝修改/删除");
        }
        objectStore.delete(evidence.objectRef());
    }

    /** 搜索分页：页大小取 min(maxSearchResults, 100)（PageRequest 上限 100；返回≤100 仍满足单次≤1000 的上限）。 */
    private PageRequest searchPage() {
        return PageRequest.of(1, Math.min(props.maxSearchResults(), com.dlp.platform.common.api.ApiConstants.MAX_PAGE_SIZE));
    }

    private void validateTimeRange(Instant from, Instant to) {
        if (from != null && to != null) {
            if (from.isAfter(to)) {
                throw new ValidationException(ErrorCode.INVALID_TIME_RANGE, "起始时间晚于结束时间");
            }
            if (Duration.between(from, to).toDays() > props.maxSearchSpanDays()) {
                throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE,
                        "时间跨度超过上限：" + props.maxSearchSpanDays() + " 天");
            }
        }
    }
}
