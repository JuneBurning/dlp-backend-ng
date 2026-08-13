package com.dlp.platform.ueba.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.common.storage.LineageGraph;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ueba.api.EntityListItem;
import com.dlp.platform.ueba.api.EntityProfile;
import com.dlp.platform.ueba.api.EntityRiskScore;
import com.dlp.platform.ueba.api.GraphRequest;
import com.dlp.platform.ueba.api.PeerGroup;
import com.dlp.platform.ueba.config.UebaProperties;
import com.dlp.platform.ueba.repository.EntityStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

/**
 * UEBA 行为分析服务（Req 6.1–6.7）。
 */
@Service
public class UebaService {

    private static final Logger log = LoggerFactory.getLogger(UebaService.class);

    private final EntityStore entityStore;
    private final GraphStore graphStore;
    private final TenantGuard guard;
    private final UebaProperties props;

    public UebaService(EntityStore entityStore, GraphStore graphStore, TenantGuard guard, UebaProperties props) {
        this.entityStore = entityStore;
        this.graphStore = graphStore;
        this.guard = guard;
        this.props = props;
    }

    /** 实体清单（分页 + 可选类型/关键字过滤），供前端 entity-master 列表页。 */
    public com.dlp.platform.common.api.Page<EntityListItem> listEntities(
            String typeFilter, String keyword, com.dlp.platform.common.api.PageRequest pageReq) {
        String tenantId = guard.currentTenantId();
        List<EntityListItem> all = entityStore.findByTenant(tenantId).stream()
                .filter(e -> typeFilter == null || typeFilter.isBlank()
                        || (e.type() != null && e.type().getCode().equalsIgnoreCase(typeFilter)))
                .filter(e -> keyword == null || keyword.isBlank()
                        || e.entityId().toLowerCase().contains(keyword.toLowerCase()))
                .sorted((a, b) -> Double.compare(b.riskScore(), a.riskScore()))
                .map(UebaService::toListItem)
                .toList();
        int from = Math.min((pageReq.getPage() - 1) * pageReq.getSize(), all.size());
        int to = Math.min(from + pageReq.getSize(), all.size());
        List<EntityListItem> pageData = all.subList(from, to);
        return com.dlp.platform.common.api.Page.of(pageData, all.size(), pageReq);
    }

    /** 实体画像（Req 6.1/6.6）。 */
    public EntityProfile getEntityProfile(String entityId) {
        return toProfile(requireEntity(entityId));
    }

    /** 同类群组（Req 6.4/6.6）。 */
    public PeerGroup getPeerGroup(String entityId) {
        EntityStore.StoredEntity e = requireEntity(entityId);
        return new PeerGroup(entityId, e.peerGroup(), "peer-group");
    }

    /** 风险评分（Req 6.5/6.6），0-100。 */
    public EntityRiskScore scoreEntity(String entityId) {
        EntityStore.StoredEntity e = requireEntity(entityId);
        double score = Math.max(0, Math.min(100, e.riskScore()));
        return new EntityRiskScore(entityId, score);
    }

    /**
     * 多跳关系图谱（Req 6.2/6.3/6.7）：depth 1-6 校验；超时熔断返回已完成跳数的部分子图并标示受限。
     */
    public LineageGraph getRelationshipGraph(String entityId, GraphRequest req) {
        String tenantId = guard.currentTenantId();
        requireEntity(entityId); // 实体不存在则拒绝（Req 6.6）
        int depth = req.depth();
        if (depth < 1 || depth > props.maxDepth()) {
            throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE,
                    "深度须在 1-" + props.maxDepth() + " 之间，实际：" + depth);
        }

        long timeoutMs = props.graphTimeoutSeconds() * 1000L;
        long start = System.nanoTime();
        Set<String> visited = new HashSet<>();
        visited.add(entityId);
        List<String> nodes = new ArrayList<>();
        nodes.add(entityId);
        List<Relationship> edges = new ArrayList<>();
        List<String> frontier = new ArrayList<>();
        frontier.add(entityId);
        int expanded = 0;
        boolean truncated = false;

        while (!frontier.isEmpty() && expanded < depth) {
            List<String> next = new ArrayList<>();
            for (String current : frontier) {
                for (Relationship rel : graphStore.neighbors(tenantId, current)) {
                    String other = rel.from().equals(current) ? rel.to() : rel.from();
                    if (visited.add(other)) {
                        nodes.add(other);
                        edges.add(rel);
                        next.add(other);
                    }
                }
            }
            if (next.isEmpty()) {
                break; // 已完全展开，无更多层
            }
            frontier = next;
            expanded++;
            if (elapsedMs(start) >= timeoutMs) {
                truncated = true; // 超时熔断：返回已完成跳数的部分子图（Req 6.7）
                break;
            }
        }
        if (!frontier.isEmpty() && expanded >= depth) {
            truncated = true; // 达到深度上限仍有未展开节点
        }
        log.info("关系图谱 tenantId={} entity={} depth={}/{} truncated={}", tenantId, entityId, expanded, depth, truncated);
        return new LineageGraph(entityId, nodes, edges, expanded, truncated);
    }

    private EntityStore.StoredEntity requireEntity(String entityId) {
        String tenantId = guard.currentTenantId();
        return entityStore.findById(tenantId, entityId)
                .orElseThrow(() -> new NotFoundException("实体不存在：" + entityId));
    }

    private static EntityProfile toProfile(EntityStore.StoredEntity e) {
        return new EntityProfile(e.entityId(), e.tenantId(), e.type(), e.attributes(),
                e.riskScore(), e.baseline(), e.peerGroup());
    }

    private static EntityListItem toListItem(EntityStore.StoredEntity e) {
        double score = Math.max(0, Math.min(100, e.riskScore()));
        return new EntityListItem(e.entityId(), e.type(), score, riskLevel(score),
                e.peerGroup() == null ? 0 : e.peerGroup().size());
    }

    private static String riskLevel(double score) {
        if (score >= 80) {
            return "critical";
        }
        if (score >= 60) {
            return "high";
        }
        if (score >= 40) {
            return "medium";
        }
        return "low";
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
