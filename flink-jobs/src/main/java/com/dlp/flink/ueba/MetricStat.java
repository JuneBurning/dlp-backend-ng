package com.dlp.flink.ueba;

import java.util.Collection;

/**
 * 单行为度量统计（Welford 在线方差）。
 *
 * @param mean        分钟桶值序列均值
 * @param stddev      标准差（样本数 &lt; 2 时为 0）
 * @param sampleCount 样本数（分钟桶数）
 * @param latestValue 最新一分钟桶的度量值
 */
public record MetricStat(double mean, double stddev, long sampleCount, double latestValue) implements java.io.Serializable {

    /** 对一分钟桶值序列做 Welford，求 mean/stddev/count + 最新桶值。空序列 → 全 0。 */
    public static MetricStat of(Collection<Double> bucketValues, double latestValue) {
        if (bucketValues == null || bucketValues.isEmpty()) {
            return new MetricStat(0, 0, 0, 0);
        }
        double mean = 0, m2 = 0;
        int k = 0;
        for (double v : bucketValues) {
            k++;
            double delta = v - mean;
            mean += delta / k;
            m2 += delta * (v - mean);
        }
        double stddev = k > 1 ? Math.sqrt(m2 / (k - 1)) : 0;
        return new MetricStat(mean, stddev, k, latestValue);
    }
}
