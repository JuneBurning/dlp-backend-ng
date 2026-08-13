package com.dlp.platform.common.storage;

import java.time.Instant;

/**
 * 带维度的趋势桶：桶起始时刻 + 维度值 + 该桶内该维度的数据点计数。
 * 用于"按天×严重级别"这类二维聚合（如仪表盘告警趋势 critical/medium 每日计数）。
 */
public record DimensionTrendBucket(Instant bucketStart, String dimension, long count) {
}
