package com.dlp.platform.aidr.service;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.storage.VectorHit;
import com.dlp.platform.common.storage.VectorStore;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.common.tenant.TenantRegistry;
import com.dlp.platform.aidr.api.AccessLogIngestRequest;
import com.dlp.platform.aidr.api.AccessLogQueryRequest;
import com.dlp.platform.aidr.api.SemanticSearchRequest;
import com.dlp.platform.aidr.config.AidrProperties;
import com.dlp.platform.aidr.domain.AccessLog;
import com.dlp.platform.aidr.domain.AiApp;
import com.dlp.platform.aidr.embedding.EmbeddingService;
import com.dlp.platform.aidr.repository.AidrStore;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * AIDR 服务（Req 10.1–10.6）。
 */
@Service
public class AidrService {

    private final AidrStore store;
    private final VectorStore vectorStore;
    private final TenantGuard guard;
    private final AidrProperties props;
    private final TenantRegistry tenantRegistry;
    private final EmbeddingService embeddingService;

    public AidrService(AidrStore store, VectorStore vectorStore, TenantGuard guard, AidrProperties props,
                      TenantRegistry tenantRegistry, EmbeddingService embeddingService) {
        this.store = store;
        this.vectorStore = vectorStore;
        this.guard = guard;
        this.props = props;
        this.tenantRegistry = tenantRegistry;
        this.embeddingService = embeddingService;
    }

    /** AI 应用清单（Req 10.1/10.2）：租户不存在→拒绝；无应用返回空列表。 */
    public List<AiApp> listAiApps() {
        String tenantId = guard.currentTenantId();
        if (!tenantRegistry.exists(tenantId)) {
            throw new BusinessRuleException(ErrorCode.NOT_FOUND, "租户不存在：" + tenantId);
        }
        return store.findApps(tenantId);
    }

    /**
     * 摄取 AI 访问日志（对接摄取管道，POST /api/aidr/logs）。落 AidrStore 并返回 logId。
     * 用量统计由控制器层 UsageStatsService.record 串联（本方法仅日志落库）。
     */
    public String ingestAccessLog(AccessLogIngestRequest req) {
        String tenantId = guard.currentTenantId();
        if (req.appId() == null || req.appId().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "appId 不能为空");
        }
        String logId = "al-" + java.util.UUID.randomUUID();
        java.util.Map<String, Object> fields = new java.util.LinkedHashMap<>();
        if (req.user() != null) fields.put("user", req.user());
        if (req.action() != null) fields.put("action", req.action());
        if (req.risk() != null) fields.put("risk", req.risk());
        fields.put("blocked", req.blocked());
        fields.put("highRisk", req.highRisk());
        if (req.extra() != null) fields.putAll(req.extra());
        AccessLog log = new AccessLog(logId, tenantId, req.appId(), java.time.Instant.now(), fields);
        store.putLog(log);
        return logId;
    }

    /** AI 访问日志查询（Req 10.3/10.4）：默认每页 20、最大 100、页码从 1 起。 */
    public Page<AccessLog> queryAccessLogs(AccessLogQueryRequest req) {
        String tenantId = guard.currentTenantId();
        PageRequest page = PageRequest.of(req.page(), req.size());
        if (page.getSize() > props.maxLogPageSize()) {
            throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE,
                    "每页大小不能超过 " + props.maxLogPageSize());
        }
        var filtered = store.findLogs(tenantId).stream()
                .filter(l -> req.appId() == null || req.appId().isBlank() || l.appId().equals(req.appId()))
                .filter(l -> req.from() == null || !l.timestamp().isBefore(req.from()))
                .filter(l -> req.to() == null || !l.timestamp().isAfter(req.to()))
                .sorted(Comparator.comparing(AccessLog::timestamp).reversed())
                .toList();
        long total = filtered.size();
        List<AccessLog> data = filtered.stream().skip(page.offset()).limit(page.getSize()).toList();
        return Page.of(data, total, page);
    }

    /** 语义检索（Req 10.5/10.6）：按相似度降序返回 ≤topK 的向量命中，无命中返回空列表。 */
    public List<VectorHit> semanticSearch(SemanticSearchRequest req) {
        String tenantId = guard.currentTenantId();
        if (req.prompt() == null || req.prompt().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "查询文本不能为空");
        }
        int topK = req.topK();
        if (topK < 1 || topK > props.maxTopK()) {
            throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE,
                    "topK 必须在 1-" + props.maxTopK() + " 之间，实际：" + topK);
        }
        float[] vector = embed(req.prompt());
        return vectorStore.search(tenantId, vector, topK);
    }

    /** 嵌入文本（委托 {@link EmbeddingService}；供测试与服务内部使用）。 */
    float[] embed(String text) {
        return embeddingService.embed(text);
    }
}
