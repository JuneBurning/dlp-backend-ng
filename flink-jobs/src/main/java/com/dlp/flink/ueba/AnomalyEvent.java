package com.dlp.flink.ueba;

import com.dlp.platform.common.enums.EntityType;

/**
 * 异常事件（基线偏离或群体偏离超阈值），喂给 RiskScoreAccumulator。
 *
 * @param tenantId  租户
 * @param entityType 实体类型
 * @param entityId  实体 ID
 * @param metric    度量名
 * @param zScore    偏离 z 值
 * @param source    "baseline" 或 "peer"
 * @param ts        事件时间（epoch millis）
 */
public record AnomalyEvent(
        String tenantId,
        EntityType entityType,
        String entityId,
        String metric,
        double zScore,
        String source,
        long ts
) implements java.io.Serializable {
}
