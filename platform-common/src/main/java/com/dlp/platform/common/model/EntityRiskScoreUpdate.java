package com.dlp.platform.common.model;

import com.dlp.platform.common.enums.EntityType;

import java.time.Instant;

/**
 * UEBA 实体风险评分更新（flink-jobs 在线滚动风险引擎产出，经 {@code ueba-risk-scores} Topic 交 ueba-service 落库）。
 *
 * <p>flink-jobs 的 RiskScoreAccumulator 消费基线偏离/群体偏离异常，按实体累积风险分（指数衰减），
 * 持续产出实体当前风险分（0-100）。design.md §3.6 风险模型支柱（在线风险评分）。
 *
 * @param tenantId    租户
 * @param entityType  实体类型
 * @param entityId    实体 ID
 * @param riskScore   当前滚动风险分（0-100，clamp）
 * @param computedAt  计算时刻
 */
public record EntityRiskScoreUpdate(
        String tenantId,
        EntityType entityType,
        String entityId,
        double riskScore,
        Instant computedAt
) implements java.io.Serializable {
}
