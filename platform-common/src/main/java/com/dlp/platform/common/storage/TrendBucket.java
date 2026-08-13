package com.dlp.platform.common.storage;

import java.time.Instant;

/**
 * 趋势聚合的时间桶：桶起始时刻 + 该桶内数据点计数。
 */
public record TrendBucket(Instant bucketStart, long count) {

    /** 分桶粒度。 */
    public enum Granularity {
        HOUR,
        DAY
    }
}
