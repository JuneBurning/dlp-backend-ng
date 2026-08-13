package com.dlp.platform.common.storage;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存版时序存储（默认兜底）。按 tenantId 分区；每序列保留数据点。
 */
public class InMemoryTimeSeriesStore implements TimeSeriesStore {

    private record Point(Map<String, Object> data, Instant timestamp) {
    }

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<Point>> byTenantSeries = new ConcurrentHashMap<>();

    @Override
    public void write(String tenantId, String series, Map<String, Object> point, Instant timestamp) {
        byTenantSeries.computeIfAbsent(key(tenantId, series), k -> new CopyOnWriteArrayList<>())
                .add(new Point(point == null ? Map.of() : Map.copyOf(point), timestamp == null ? Instant.now() : timestamp));
    }

    @Override
    public long count(String tenantId, String series) {
        return byTenantSeries.getOrDefault(key(tenantId, series), new CopyOnWriteArrayList<>()).size();
    }

    @Override
    public java.util.List<TrendBucket> trend(String tenantId, String series, Instant from, Instant to,
                                             TrendBucket.Granularity bucket) {
        java.time.temporal.ChronoUnit unit = bucket == TrendBucket.Granularity.DAY
                ? java.time.temporal.ChronoUnit.DAYS : java.time.temporal.ChronoUnit.HOURS;
        java.util.Map<Instant, Long> counts = new java.util.TreeMap<>();
        for (Point p : byTenantSeries.getOrDefault(key(tenantId, series), new CopyOnWriteArrayList<>())) {
            Instant ts = p.timestamp();
            if ((from != null && ts.isBefore(from)) || (to != null && !ts.isBefore(to))) {
                continue;
            }
            Instant bucketStart = ts.truncatedTo(unit);
            counts.merge(bucketStart, 1L, Long::sum);
        }
        List<TrendBucket> out = new ArrayList<>();
        counts.forEach((k, v) -> out.add(new TrendBucket(k, v)));
        return out;
    }

    @Override
    public java.util.Map<String, Long> countByDimension(String tenantId, String series, String dimension,
                                                         Instant from, Instant to) {
        java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
        for (Point p : byTenantSeries.getOrDefault(key(tenantId, series), new CopyOnWriteArrayList<>())) {
            Instant ts = p.timestamp();
            if ((from != null && ts.isBefore(from)) || (to != null && !ts.isBefore(to))) {
                continue;
            }
            Object v = p.data().get(dimension);
            if (v == null) {
                continue;
            }
            counts.merge(v.toString(), 1L, Long::sum);
        }
        return counts;
    }

    @Override
    public List<DimensionTrendBucket> trendByDimension(String tenantId, String series, String dimension,
                                                       Instant from, Instant to, TrendBucket.Granularity bucket) {
        java.time.temporal.ChronoUnit unit = bucket == TrendBucket.Granularity.DAY
                ? java.time.temporal.ChronoUnit.DAYS : java.time.temporal.ChronoUnit.HOURS;
        // key = bucketStart + "|" + dimension value
        java.util.Map<String, long[]> agg = new java.util.TreeMap<>();
        for (Point p : byTenantSeries.getOrDefault(key(tenantId, series), new CopyOnWriteArrayList<>())) {
            Instant ts = p.timestamp();
            if ((from != null && ts.isBefore(from)) || (to != null && !ts.isBefore(to))) {
                continue;
            }
            Object v = p.data().get(dimension);
            if (v == null) {
                continue;
            }
            String bucketKey = ts.truncatedTo(unit) + "|" + v;
            agg.computeIfAbsent(bucketKey, k -> new long[]{0})[0]++;
        }
        List<DimensionTrendBucket> out = new ArrayList<>();
        agg.forEach((k, v) -> {
            int sep = k.indexOf('|');
            out.add(new DimensionTrendBucket(Instant.parse(k.substring(0, sep)),
                    k.substring(sep + 1), v[0]));
        });
        return out;
    }

    public List<Map<String, Object>> points(String tenantId, String series) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Point p : byTenantSeries.getOrDefault(key(tenantId, series), new CopyOnWriteArrayList<>())) {
            out.add(p.data());
        }
        return out;
    }

    public void clear() {
        byTenantSeries.clear();
    }

    private static String key(String tenantId, String series) {
        return tenantId + ":" + series;
    }
}
