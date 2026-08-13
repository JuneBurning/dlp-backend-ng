package com.dlp.platform.ueba.repository;

import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.Entity;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * UEBA 实体存储抽象。保存实体画像、行为基线、风险评分与同类群组成员。
 * 生产实现为 {@link NebulaEntityStore}（NebulaGraph 顶点）；测试用内存双 {@code InMemoryEntityStore}。
 */
public interface EntityStore {

    record StoredEntity(
            String entityId, String tenantId, EntityType type,
            Map<String, Object> attributes, double riskScore,
            Entity.BehaviorBaseline baseline, List<String> peerGroup
    ) {
    }

    void put(StoredEntity e);

    Optional<StoredEntity> findById(String tenantId, String entityId);

    /**
     * 仅更新行为基线（保留 riskScore/attributes/peerGroup）。
     * 由 flink-jobs 基线回流驱动（{@code ueba-baselines} → BaselineConsumer）。
     * 实体不存在时创建最小桩（type=ASSET），riskScore 沿用种子或上次值。
     */
    void updateBaseline(String tenantId, String entityId, Entity.BehaviorBaseline baseline);

    /**
     * 仅更新风险评分（保留 baseline/attributes/peerGroup）。
     * 由 flink-jobs 在线风险引擎驱动（{@code ueba-risk-scores} → RiskScoreConsumer）。
     * 实体不存在时创建最小桩（type=ASSET，baseline=0）。
     */
    void updateRiskScore(String tenantId, String entityId, double riskScore);

    /**
     * 仅更新行为基线与风险评分（保留 attributes/peerGroup）。
     * 实体不存在时应创建最小桩（type=ASSET）以便后续 scoreEntity 查询。
     */
    void updateBaselineAndScore(String tenantId, String entityId,
                                 Entity.BehaviorBaseline baseline, double riskScore);

    List<StoredEntity> findByTenant(String tenantId);

    /** 是否已存在任一实体（用于种子初始化幂等判断）。 */
    boolean hasAny(String tenantId);

    void clear();
}
