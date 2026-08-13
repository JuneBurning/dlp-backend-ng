package com.dlp.platform.common.storage.nebula;

import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.common.storage.LineageGraph;
import com.dlp.platform.common.storage.TenantIdValidator;
import com.vesoft.nebula.client.graph.data.ResultSet;
import com.vesoft.nebula.client.graph.data.ValueWrapper;
import com.vesoft.nebula.client.graph.exception.IOErrorException;
import com.vesoft.nebula.client.graph.net.Session;
import com.vesoft.nebula.client.graph.SessionPool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * NebulaGraph 实现的图库（替代 InMemoryGraphStore）。
 *
 * <p>Schema 设计（单图空间 + 属性级租户隔离）：
 * <ul>
 *   <li>VID = {@code tenantId:entityId}，保证顶点在租户维度天然隔离；</li>
 *   <li>TAG {@code entity(tenant_id string, entity_id string)}；</li>
 *   <li>EDGE {@code rel(tenant_id string, rel_type string, weight double, observed_at int)}；</li>
 *   <li>租户索引：所有查询均带 {@code rel.tenant_id == $tenantId} 谓词（Req 13.4 图空间租户隔离）。</li>
 * </ul>
 *
 * <p>血缘 {@link #lineage} 沿 rel_type='derive' 方向边 BFS 扩展；
 * 邻居 {@link #neighbors} 双向展开所有 rel_type。
 */
public class NebulaGraphStore implements GraphStore {

    private static final Logger log = LoggerFactory.getLogger(NebulaGraphStore.class);

    private final SessionPool sessionPool;

    public NebulaGraphStore(SessionPool sessionPool) {
        this.sessionPool = sessionPool;
    }

    @Override
    public void addRelationship(Relationship rel) {
        TenantIdValidator.requireNonBlank(rel.tenantId());
        String tenant = rel.tenantId();
        String fromVid = vid(tenant, rel.from());
        String toVid = vid(tenant, rel.to());
        long observedAt = (rel.observedAt() == null ? Instant.now() : rel.observedAt()).getEpochSecond();

        // 幂等 upsert 顶点与边。边 rank 用 relType 顺序值，区分同对顶点的不同关系类型。
        String insertVertices = String.format(
                "INSERT VERTEX entity(tenant_id, entity_id) VALUES %s:(%s, %s), %s:(%s, %s);",
                quote(fromVid), quote(tenant), quote(rel.from()),
                quote(toVid), quote(tenant), quote(rel.to()));
        execute(insertVertices);

        int rank = rel.relType().ordinal();
        String insertEdge = String.format(
                "INSERT EDGE rel(tenant_id, rel_type, weight, observed_at) VALUES %s->%s@%d:(%s, %s, %f, %d);",
                quote(fromVid), quote(toVid), rank,
                quote(tenant), quote(rel.relType().getCode()), rel.weight(), observedAt);
        execute(insertEdge);
    }

    @Override
    public LineageGraph lineage(String tenantId, String assetId, int maxDepth) {
        TenantIdValidator.requireNonBlank(tenantId);
        String rootVid = vid(tenantId, assetId);
        Set<String> nodes = new LinkedHashSet<>();
        nodes.add(assetId);
        List<Relationship> edges = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        visited.add(assetId);
        List<String> frontier = new ArrayList<>();
        frontier.add(assetId);
        int depth = 0;
        boolean truncated = false;

        while (!frontier.isEmpty() && depth < maxDepth) {
            List<String> next = new ArrayList<>();
            for (String currentId : frontier) {
                // 沿 derive 边单向扩展（数据血缘方向）。
                String ngql = String.format(
                        "GO FROM %s OVER rel WHERE rel.tenant_id == %s AND rel.rel_type == \"derive\" "
                                + "YIELD src(edge) AS s, dst(edge) AS d, rel.weight AS w, rel.observed_at AS ts;",
                        quote(vid(tenantId, currentId)), quote(tenantId));
                ResultSet rs = execute(ngql);
                for (int i = 0; i < rs.rowsSize(); i++) {
                    ResultSet.Record row = rs.rowValues(i);
                    String dstId = stripTenant(tenantId, asString(row.get("d")));
                    if (dstId == null) {
                        continue;
                    }
                    double weight = asDouble(row.get("w"));
                    long ts = asLong(row.get("ts"));
                    if (visited.add(dstId)) {
                        nodes.add(dstId);
                        next.add(dstId);
                    }
                    edges.add(new Relationship(currentId, dstId, tenantId, RelType.DERIVE, weight,
                            Instant.ofEpochSecond(ts > 0 ? ts : Instant.now().getEpochSecond())));
                }
            }
            if (next.isEmpty()) {
                break;
            }
            frontier = next;
            depth++;
        }
        if (!frontier.isEmpty() && depth >= maxDepth) {
            truncated = true;
        }
        log.debug("nebula lineage tenant={} root={} depth={} truncated={}", tenantId, assetId, depth, truncated);
        return new LineageGraph(assetId, new ArrayList<>(nodes), edges, depth, truncated);
    }

    @Override
    public List<Relationship> neighbors(String tenantId, String entityId) {
        TenantIdValidator.requireNonBlank(tenantId);
        // 双向展开所有关系类型（供 UEBA 多跳）。
        String ngql = String.format(
                "GO FROM %s OVER rel BIDIRECT WHERE rel.tenant_id == %s "
                        + "YIELD src(edge) AS s, dst(edge) AS d, rel.rel_type AS rt, rel.weight AS w, rel.observed_at AS ts;",
                quote(vid(tenantId, entityId)), quote(tenantId));
        ResultSet rs = execute(ngql);
        List<Relationship> result = new ArrayList<>();
        for (int i = 0; i < rs.rowsSize(); i++) {
            ResultSet.Record row = rs.rowValues(i);
            String srcId = stripTenant(tenantId, asString(row.get("s")));
            String dstId = stripTenant(tenantId, asString(row.get("d")));
            if (srcId == null || dstId == null) {
                continue;
            }
            RelType relType = parseRelType(asString(row.get("rt")));
            double weight = asDouble(row.get("w"));
            long ts = asLong(row.get("ts"));
            result.add(new Relationship(srcId, dstId, tenantId, relType, weight,
                    Instant.ofEpochSecond(ts > 0 ? ts : Instant.now().getEpochSecond())));
        }
        return result;
    }

    // ---- helpers ----

    private ResultSet execute(String ngql) {
        try {
            ResultSet rs = sessionPool.execute(ngql);
            if (rs != null && !rs.isSucceeded()) {
                throw new NebulaGraphException("nGQL 执行失败: " + rs.getErrorMessage() + " | stmt=" + ngql);
            }
            return rs;
        } catch (NebulaGraphException e) {
            throw e;
        } catch (Exception e) {
            throw new NebulaGraphException("nGQL 执行异常: " + ngql, e);
        }
    }

    /** VID = tenantId:entityId，保证跨租户顶点隔离。 */
    private static String vid(String tenantId, String entityId) {
        return tenantId + ":" + entityId;
    }

    /** 从 VID 还原 entityId；tenant 前缀不匹配返回 null（防跨租户泄露）。 */
    private static String stripTenant(String tenantId, String vid) {
        if (vid == null) {
            return null;
        }
        String prefix = tenantId + ":";
        return vid.startsWith(prefix) ? vid.substring(prefix.length()) : null;
    }

    private static RelType parseRelType(String code) {
        try {
            return RelType.fromCode(code);
        } catch (RuntimeException e) {
            return RelType.ACCESS;
        }
    }

    /** nGQL 字符串字面量：转义双引号与反斜杠后用双引号包裹。 */
    private static String quote(String s) {
        String escaped = s.replace("\\", "\\\\").replace("\"", "\\\"");
        return "\"" + escaped + "\"";
    }

    private static String asString(ValueWrapper v) {
        try {
            if (v == null || v.isNull()) {
                return null;
            }
            if (v.isString()) {
                return new String(v.asString());
            }
            return v.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static double asDouble(ValueWrapper v) {
        try {
            if (v == null || v.isNull()) {
                return 0d;
            }
            if (v.isDouble()) {
                return v.asDouble();
            }
            if (v.isLong()) {
                return v.asLong();
            }
        } catch (Exception e) {
            // ignore
        }
        return 0d;
    }

    private static long asLong(ValueWrapper v) {
        try {
            if (v == null || v.isNull()) {
                return 0L;
            }
            if (v.isLong()) {
                return v.asLong();
            }
        } catch (Exception e) {
            // ignore
        }
        return 0L;
    }
}
