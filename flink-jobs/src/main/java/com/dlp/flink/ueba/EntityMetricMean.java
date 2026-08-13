package com.dlp.flink.ueba;

import com.dlp.platform.common.enums.EntityType;

import java.time.Instant;

/**
 * 单实体单度量均值（群体基线窗口的输入元素）。
 */
public record EntityMetricMean(
        String tenantId,
        EntityType entityType,
        String entityId,
        String metric,
        double mean,
        Instant windowEnd
) implements java.io.Serializable {
}
