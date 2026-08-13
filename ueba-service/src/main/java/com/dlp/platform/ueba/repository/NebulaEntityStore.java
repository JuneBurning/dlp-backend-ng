package com.dlp.platform.ueba.repository;

import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.Entity;
import com.dlp.platform.common.storage.nebula.NebulaGraphException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vesoft.nebula.client.graph.data.ResultSet;
import com.vesoft.nebula.client.graph.data.ValueWrapper;
import com.vesoft.nebula.client.graph.SessionPool;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * NebulaGraph 顶点存储的 UEBA 实体画像（生产实现）。
 *
 * <p>使用独立 TAG {@code ueba_profile}，与 platform-common 的通用 {@code entity} TAG 解耦：
 * {@code ueba_profile(tenant_id, entity_id, entity_type, risk_score, mean, stddev,
 * sample_count, peer_group, attributes)}，其中 peer_group / attributes 存 JSON 字符串。
 * VID 与 NebulaGraphStore 一致（{@code tenantId:entityId}），使画像顶点与关系边天然对齐。
 */
public class NebulaEntityStore implements EntityStore {

    private static final Logger log = LoggerFactory.getLogger(NebulaEntityStore.class);

    private final SessionPool sessionPool;
    private final ObjectMapper objectMapper;
    private final boolean autoInitSchema;

    public NebulaEntityStore(SessionPool sessionPool, ObjectMapper objectMapper, boolean autoInitSchema) {
        this.sessionPool = sessionPool;
        this.objectMapper = objectMapper;
        this.autoInitSchema = autoInitSchema;
    }

    @PostConstruct
    public void initSchema() {
        if (!autoInitSchema) {
            return;
        }
        execute("CREATE TAG IF NOT EXISTS ueba_profile(tenant_id string, entity_id string, "
                + "entity_type string, risk_score double, mean double, stddev double, "
                + "sample_count int, peer_group string, attributes string);");
        execute("CREATE TAG INDEX IF NOT EXISTS idx_ueba_tenant ON ueba_profile(tenant_id(64));");
        log.info("NebulaGraph ueba_profile schema 就绪");
    }

    @Override
    public void put(StoredEntity e) {
        String vid = vid(e.tenantId(), e.entityId());
        Entity.BehaviorBaseline b = e.baseline() == null ? new Entity.BehaviorBaseline(0, 0, 0) : e.baseline();
        String peerJson = writeJson(e.peerGroup());
        String attrsJson = writeJson(e.attributes());
        String ngql = String.format(
                "INSERT VERTEX ueba_profile(tenant_id, entity_id, entity_type, risk_score, mean, stddev, "
                        + "sample_count, peer_group, attributes) VALUES %s:(%s, %s, %s, %f, %f, %f, %d, %s, %s);",
                quote(vid), quote(e.tenantId()), quote(e.entityId()),
                quote(e.type() == null ? "" : e.type().getCode()),
                e.riskScore(), b.mean(), b.stddev(), b.sampleCount(),
                quote(peerJson), quote(attrsJson));
        execute(ngql);
    }

    @Override
    public void updateBaseline(String tenantId, String entityId, Entity.BehaviorBaseline baseline) {
        Entity.BehaviorBaseline b = baseline == null ? new Entity.BehaviorBaseline(0, 0, 0) : baseline;
        StoredEntity existing = findById(tenantId, entityId).orElse(null);
        if (existing == null) {
            put(new StoredEntity(entityId, tenantId, EntityType.ASSET,
                    java.util.Map.of(), 0, b, java.util.List.of()));
            return;
        }
        String ngql = String.format(
                "UPDATE VERTEX ON ueba_profile %s SET mean=%f, stddev=%f, sample_count=%d;",
                quote(vid(tenantId, entityId)), b.mean(), b.stddev(), b.sampleCount());
        execute(ngql);
    }

    @Override
    public void updateRiskScore(String tenantId, String entityId, double riskScore) {
        StoredEntity existing = findById(tenantId, entityId).orElse(null);
        if (existing == null) {
            put(new StoredEntity(entityId, tenantId, EntityType.ASSET,
                    java.util.Map.of(), riskScore, new Entity.BehaviorBaseline(0, 0, 0), java.util.List.of()));
            return;
        }
        String ngql = String.format(
                "UPDATE VERTEX ON ueba_profile %s SET risk_score=%f;",
                quote(vid(tenantId, entityId)), riskScore);
        execute(ngql);
    }

    @Override
    public void updateBaselineAndScore(String tenantId, String entityId,
                                       Entity.BehaviorBaseline baseline, double riskScore) {
        Entity.BehaviorBaseline b = baseline == null ? new Entity.BehaviorBaseline(0, 0, 0) : baseline;
        // 实体可能尚不存在：先幂等 upsert 最小顶点，再 UPDATE 基线/评分字段。
        StoredEntity existing = findById(tenantId, entityId).orElse(null);
        if (existing == null) {
            put(new StoredEntity(entityId, tenantId, EntityType.ASSET,
                    java.util.Map.of(), riskScore, b, java.util.List.of()));
            return;
        }
        String ngql = String.format(
                "UPDATE VERTEX ON ueba_profile %s SET risk_score=%f, mean=%f, stddev=%f, sample_count=%d;",
                quote(vid(tenantId, entityId)), riskScore, b.mean(), b.stddev(), b.sampleCount());
        execute(ngql);
    }

    @Override
    public Optional<StoredEntity> findById(String tenantId, String entityId) {
        String ngql = String.format(
                "FETCH PROP ON ueba_profile %s YIELD ueba_profile.tenant_id AS tid, "
                        + "ueba_profile.entity_id AS eid, ueba_profile.entity_type AS etype, "
                        + "ueba_profile.risk_score AS score, ueba_profile.mean AS mean, "
                        + "ueba_profile.stddev AS stddev, ueba_profile.sample_count AS sc, "
                        + "ueba_profile.peer_group AS pg, ueba_profile.attributes AS attrs;",
                quote(vid(tenantId, entityId)));
        ResultSet rs = execute(ngql);
        if (rs == null || rs.rowsSize() == 0) {
            return Optional.empty();
        }
        ResultSet.Record row = rs.rowValues(0);
        String tid = asString(row.get("tid"));
        // 租户校验：VID 前缀已隔离，这里再确认属性一致，防跨租户读取
        if (tid == null || !tid.equals(tenantId)) {
            return Optional.empty();
        }
        return Optional.of(toEntity(row, tenantId));
    }

    @Override
    public List<StoredEntity> findByTenant(String tenantId) {
        String ngql = String.format(
                "LOOKUP ON ueba_profile WHERE ueba_profile.tenant_id == %s "
                        + "YIELD ueba_profile.tenant_id AS tid, ueba_profile.entity_id AS eid, "
                        + "ueba_profile.entity_type AS etype, ueba_profile.risk_score AS score, "
                        + "ueba_profile.mean AS mean, ueba_profile.stddev AS stddev, "
                        + "ueba_profile.sample_count AS sc, ueba_profile.peer_group AS pg, "
                        + "ueba_profile.attributes AS attrs;",
                quote(tenantId));
        ResultSet rs = execute(ngql);
        List<StoredEntity> result = new ArrayList<>();
        if (rs == null) {
            return result;
        }
        for (int i = 0; i < rs.rowsSize(); i++) {
            result.add(toEntity(rs.rowValues(i), tenantId));
        }
        return result;
    }

    @Override
    public boolean hasAny(String tenantId) {
        String ngql = String.format(
                "LOOKUP ON ueba_profile WHERE ueba_profile.tenant_id == %s YIELD id(vertex) AS vid | LIMIT 1;",
                quote(tenantId));
        ResultSet rs = execute(ngql);
        return rs != null && rs.rowsSize() > 0;
    }

    @Override
    public void clear() {
        // 生产环境不提供全量清空（避免误删）。测试用内存双负责清理。
        throw new UnsupportedOperationException("NebulaEntityStore 不支持 clear()");
    }

    // ---- helpers ----

    private StoredEntity toEntity(ResultSet.Record row, String tenantId) {
        String eid = asString(row.get("eid"));
        EntityType type = parseType(asString(row.get("etype")));
        double score = asDouble(row.get("score"));
        Entity.BehaviorBaseline baseline = new Entity.BehaviorBaseline(
                asDouble(row.get("mean")), asDouble(row.get("stddev")), asLong(row.get("sc")));
        List<String> peerGroup = readList(asString(row.get("pg")));
        Map<String, Object> attrs = readMap(asString(row.get("attrs")));
        return new StoredEntity(eid, tenantId, type, attrs, score, baseline, peerGroup);
    }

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

    private String writeJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o == null ? List.of() : o);
        } catch (Exception e) {
            return "[]";
        }
    }

    private List<String> readList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception e) {
            return List.of();
        }
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static EntityType parseType(String code) {
        try {
            return EntityType.fromCode(code);
        } catch (RuntimeException e) {
            return EntityType.USER;
        }
    }

    private static String vid(String tenantId, String entityId) {
        return tenantId + ":" + entityId;
    }

    private static String quote(String s) {
        String v = s == null ? "" : s;
        return "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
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
            if (v.isDouble()) {
                return (long) v.asDouble();
            }
        } catch (Exception e) {
            // ignore
        }
        return 0L;
    }
}
