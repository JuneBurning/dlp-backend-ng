package com.dlp.platform.common.model;

import com.dlp.platform.common.enums.EntityType;

import java.time.Instant;

/**
 * UEBA 行为基线更新（flink-jobs 在线基线计算产出，经 {@code ueba-baselines} Topic 交 ueba-service 落库）。
 *
 * <p>由 Flink 滑动窗口聚合计算：每行为度量按分钟桶聚值后 Welford 在线算法累计 mean/stddev，窗口触发产出。
 * ueba-service 据此更新 {@link EntityStore.StoredEntity#baseline()}（design.md:220）。
 *
 * @param tenantId    租户（贯穿分区键，Req 13.4）
 * @param entityType  实体类型
 * @param entityId    实体 ID
 * @param metric      行为度量名（event_count/distinct_action/off_hours_count/channel_diversity/distinct_dst_ip/distinct_dst_port/file_access_count）
 * @param mean        窗口内该度量分钟桶值的均值
 * @param stddev      标准差（样本数 &lt; 2 时为 0）
 * @param sampleCount 窗口内分钟桶样本数
 * @param latestValue 最新一分钟桶的度量值（用于偏离度计算）
 * @param windowEnd   窗口结束时间
 */
public record BaselineUpdate(
        String tenantId,
        EntityType entityType,
        String entityId,
        String metric,
        double mean,
        double stddev,
        long sampleCount,
        double latestValue,
        Instant windowEnd
) implements java.io.Serializable {
}
