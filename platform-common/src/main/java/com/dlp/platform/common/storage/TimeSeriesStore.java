package com.dlp.platform.common.storage;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 时序存储接缝（ClickHouse 抽象，Req 16）。按 tenantId 分区写入时序数据点。
 * 用于事件时序聚合、合规 OLAP、冷热分层、XDR 趋势聚合。抽象接缝：内存实现为默认兜底，
 * 真实实现对接 ClickHouse。
 */
public interface TimeSeriesStore {

    /** 写入一个时序数据点（按 tenantId 分区）。 */
    void write(String tenantId, String series, Map<String, Object> point, Instant timestamp);

    /** 统计某租户某序列的数据点数。 */
    long count(String tenantId, String series);

    /**
     * 时间桶趋势聚合：统计 [from, to) 区间内某序列按固定粒度分桶的数据点数。
     * 返回按时间升序的桶列表。用于 XDR/合规趋势曲线（ClickHouse OLAP 聚合）。
     *
     * @param bucket 分桶粒度（HOUR/DAY）
     */
    default List<TrendBucket> trend(String tenantId, String series, Instant from, Instant to, TrendBucket.Granularity bucket) {
        return List.of();
    }

    /**
     * 分组计数聚合：按某维度字段（如 severity/verdict）对区间内数据点分组计数。
     * 用于 XDR stats（各严重级别计数等）。
     */
    default Map<String, Long> countByDimension(String tenantId, String series, String dimension, Instant from, Instant to) {
        return Map.of();
    }

    /**
     * 带维度的趋势聚合：统计 [from, to) 区间内某序列按固定粒度分桶、再按维度字段（如 severity）
     * 二次分组的计数。返回按时间升序、同桶内维度值不固定的桶列表。用于仪表盘告警趋势
     * （按天×严重级别拆分 critical/medium 等）。ClickHouse 实现下推为 GROUP BY bucket, dim。
     */
    default List<DimensionTrendBucket> trendByDimension(String tenantId, String series, String dimension,
                                                        Instant from, Instant to, TrendBucket.Granularity bucket) {
        return List.of();
    }
}
