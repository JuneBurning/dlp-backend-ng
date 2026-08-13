package com.dlp.flink.ueba;

import com.dlp.platform.common.enums.EntityType;

import java.time.Instant;
import java.util.Map;

/**
 * 单实体窗口多度量统计（聚合输出，经 ProcessWindowFunction 补全 key/窗口后产出）。
 */
public record EntityMetrics(
        String tenantId,
        EntityType entityType,
        String entityId,
        Instant windowEnd,
        Map<String, MetricStat> metrics
) implements java.io.Serializable {
}
