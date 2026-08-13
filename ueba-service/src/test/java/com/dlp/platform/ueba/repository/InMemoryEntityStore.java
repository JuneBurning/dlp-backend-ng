package com.dlp.platform.ueba.repository;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存实体存储（仅测试用双）。生产用 {@link NebulaEntityStore}。
 */
public class InMemoryEntityStore implements EntityStore {

    private final ConcurrentHashMap<String, StoredEntity> byKey = new ConcurrentHashMap<>();

    @Override
    public void put(StoredEntity e) {
        byKey.put(key(e.tenantId(), e.entityId()), e);
    }

    @Override
    public void updateBaseline(String tenantId, String entityId,
                               com.dlp.platform.common.model.Entity.BehaviorBaseline baseline) {
        String k = key(tenantId, entityId);
        StoredEntity existing = byKey.get(k);
        StoredEntity updated;
        if (existing == null) {
            updated = new StoredEntity(entityId, tenantId, com.dlp.platform.common.enums.EntityType.ASSET,
                    java.util.Map.of(), 0, baseline, java.util.List.of());
        } else {
            updated = new StoredEntity(existing.entityId(), existing.tenantId(), existing.type(),
                    existing.attributes(), existing.riskScore(), baseline, existing.peerGroup());
        }
        byKey.put(k, updated);
    }

    @Override
    public void updateRiskScore(String tenantId, String entityId, double riskScore) {
        String k = key(tenantId, entityId);
        StoredEntity existing = byKey.get(k);
        StoredEntity updated;
        com.dlp.platform.common.model.Entity.BehaviorBaseline baseline = existing == null
                ? new com.dlp.platform.common.model.Entity.BehaviorBaseline(0, 0, 0) : existing.baseline();
        if (existing == null) {
            updated = new StoredEntity(entityId, tenantId, com.dlp.platform.common.enums.EntityType.ASSET,
                    java.util.Map.of(), riskScore, baseline, java.util.List.of());
        } else {
            updated = new StoredEntity(existing.entityId(), existing.tenantId(), existing.type(),
                    existing.attributes(), riskScore, existing.baseline(), existing.peerGroup());
        }
        byKey.put(k, updated);
    }

    @Override
    public void updateBaselineAndScore(String tenantId, String entityId,
                                       com.dlp.platform.common.model.Entity.BehaviorBaseline baseline,
                                       double riskScore) {
        String k = key(tenantId, entityId);
        StoredEntity existing = byKey.get(k);
        StoredEntity updated;
        if (existing == null) {
            updated = new StoredEntity(entityId, tenantId, com.dlp.platform.common.enums.EntityType.ASSET,
                    java.util.Map.of(), riskScore, baseline, java.util.List.of());
        } else {
            updated = new StoredEntity(existing.entityId(), existing.tenantId(), existing.type(),
                    existing.attributes(), riskScore, baseline, existing.peerGroup());
        }
        byKey.put(k, updated);
    }

    @Override
    public Optional<StoredEntity> findById(String tenantId, String entityId) {
        return Optional.ofNullable(byKey.get(key(tenantId, entityId)));
    }

    @Override
    public List<StoredEntity> findByTenant(String tenantId) {
        return byKey.values().stream().filter(e -> e.tenantId().equals(tenantId)).toList();
    }

    @Override
    public boolean hasAny(String tenantId) {
        return byKey.values().stream().anyMatch(e -> e.tenantId().equals(tenantId));
    }

    @Override
    public void clear() {
        byKey.clear();
    }

    private static String key(String tenantId, String entityId) {
        return tenantId + ":" + entityId;
    }
}
