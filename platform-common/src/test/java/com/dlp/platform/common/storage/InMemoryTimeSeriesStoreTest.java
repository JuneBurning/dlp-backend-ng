package com.dlp.platform.common.storage;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InMemoryTimeSeriesStore} 单元测试：写入/计数/HOUR 与 DAY 分桶/按维度计数/按维度趋势/清空。
 */
class InMemoryTimeSeriesStoreTest {

    @Test
    void writeAndCount() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        store.write("t1", "s1", Map.of("k", "v1"), t);
        store.write("t1", "s1", Map.of("k", "v2"), t);
        store.write("t1", "s2", Map.of(), t);
        store.write("t2", "s1", Map.of(), t);

        assertThat(store.count("t1", "s1")).isEqualTo(2);
        assertThat(store.count("t1", "s2")).isEqualTo(1);
        assertThat(store.count("t2", "s1")).isEqualTo(1);
        assertThat(store.count("t1", "absent")).isZero();
    }

    @Test
    void writeNullPointDefaultsToEmptyMap() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        store.write("t1", "s1", null, null);
        assertThat(store.count("t1", "s1")).isEqualTo(1);
        assertThat(store.points("t1", "s1")).hasSize(1);
        // 空数据点 → countByDimension 无匹配
        assertThat(store.countByDimension("t1", "s1", "k", null, null)).isEmpty();
    }

    @Test
    void trendHourBucketsPointsByHour() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        Instant base = Instant.parse("2026-01-01T00:30:00Z");
        store.write("t1", "s1", Map.of(), base);
        store.write("t1", "s1", Map.of(), base.plusSeconds(1200));  // +20min 同一小时
        store.write("t1", "s1", Map.of(), base.plusSeconds(3600)); // +1h 下一小时

        List<TrendBucket> trend = store.trend("t1", "s1", null, null, TrendBucket.Granularity.HOUR);
        assertThat(trend).hasSize(2);
        // 第一个桶 2 个，第二个桶 1 个
        assertThat(trend.get(0).count()).isEqualTo(2);
        assertThat(trend.get(1).count()).isEqualTo(1);
        // 桶起始时刻已按小时截断
        assertThat(trend.get(0).bucketStart()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
        assertThat(trend.get(1).bucketStart()).isEqualTo(Instant.parse("2026-01-01T01:00:00Z"));
    }

    @Test
    void trendDayBucketsByDay() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        Instant d1 = Instant.parse("2026-01-01T05:00:00Z");
        Instant d2 = Instant.parse("2026-01-02T20:00:00Z");
        store.write("t1", "s1", Map.of(), d1);
        store.write("t1", "s1", Map.of(), d1);
        store.write("t1", "s1", Map.of(), d2);

        List<TrendBucket> trend = store.trend("t1", "s1", null, null, TrendBucket.Granularity.DAY);
        assertThat(trend).hasSize(2);
        assertThat(trend.get(0).count()).isEqualTo(2);
        assertThat(trend.get(1).count()).isEqualTo(1);
        assertThat(trend.get(0).bucketStart()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void trendFiltersByFromAndTo() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        Instant a = Instant.parse("2026-01-01T00:00:00Z");
        Instant b = Instant.parse("2026-01-01T02:00:00Z");
        Instant c = Instant.parse("2026-01-01T04:00:00Z");
        store.write("t1", "s1", Map.of(), a);
        store.write("t1", "s1", Map.of(), b);
        store.write("t1", "s1", Map.of(), c);

        Instant from = a;
        Instant to = c;  // 不含上界
        List<TrendBucket> trend = store.trend("t1", "s1", from, to, TrendBucket.Granularity.HOUR);
        // a 与 b 在 [from, to) 内；c 等于 to → 排除
        long total = trend.stream().mapToLong(TrendBucket::count).sum();
        assertThat(total).isEqualTo(2);
    }

    @Test
    void countByDimensionAggregatesValues() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        store.write("t1", "s1", Map.of("sev", "critical"), t);
        store.write("t1", "s1", Map.of("sev", "critical"), t);
        store.write("t1", "s1", Map.of("sev", "medium"), t);
        store.write("t1", "s1", Map.of("other", "x"), t);

        Map<String, Long> counts = store.countByDimension("t1", "s1", "sev", null, null);
        assertThat(counts).containsEntry("critical", 2L).containsEntry("medium", 1L).hasSize(2);
    }

    @Test
    void countByDimensionRespectsTimeWindow() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        Instant a = Instant.parse("2026-01-01T00:00:00Z");
        Instant b = Instant.parse("2026-01-01T02:00:00Z");
        store.write("t1", "s1", Map.of("sev", "low"), a);
        store.write("t1", "s1", Map.of("sev", "high"), b);

        // from=a to=b 不含上界 → 只有 a 计入
        Map<String, Long> counts = store.countByDimension("t1", "s1", "sev", a, b);
        assertThat(counts).containsOnlyKeys("low");
    }

    @Test
    void countByDimensionIsTenantSeriesScoped() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        Instant t = Instant.parse("2026-01-01T00:00:00Z");
        store.write("t1", "s1", Map.of("sev", "low"), t);
        store.write("t2", "s1", Map.of("sev", "low"), t);

        assertThat(store.countByDimension("t1", "s1", "sev", null, null))
                .containsOnlyKeys("low").hasSize(1);
        assertThat(store.countByDimension("t2", "s1", "sev", null, null))
                .containsOnlyKeys("low").hasSize(1);
        assertThat(store.countByDimension("t1", "s2", "sev", null, null)).isEmpty();
    }

    @Test
    void trendByDimensionProducesBucketsPerDimensionValue() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        Instant h1 = Instant.parse("2026-01-01T00:30:00Z");
        Instant h2 = Instant.parse("2026-01-01T01:10:00Z");
        store.write("t1", "s1", Map.of("sev", "critical"), h1);
        store.write("t1", "s1", Map.of("sev", "critical"), h1);
        store.write("t1", "s1", Map.of("sev", "medium"), h1);
        store.write("t1", "s1", Map.of("sev", "critical"), h2);

        List<DimensionTrendBucket> trend = store.trendByDimension(
                "t1", "s1", "sev", null, null, TrendBucket.Granularity.HOUR);
        // h1: critical=2, medium=1; h2: critical=1
        assertThat(trend).hasSize(3);
        // 验证桶起始按小时截断 + 维度值 + 计数
        assertThat(trend).anyMatch(b ->
                b.bucketStart().equals(Instant.parse("2026-01-01T00:00:00Z"))
                        && b.dimension().equals("critical") && b.count() == 2);
        assertThat(trend).anyMatch(b ->
                b.bucketStart().equals(Instant.parse("2026-01-01T00:00:00Z"))
                        && b.dimension().equals("medium") && b.count() == 1);
        assertThat(trend).anyMatch(b ->
                b.bucketStart().equals(Instant.parse("2026-01-01T01:00:00Z"))
                        && b.dimension().equals("critical") && b.count() == 1);
    }

    @Test
    void clearRemovesAllSeries() {
        InMemoryTimeSeriesStore store = new InMemoryTimeSeriesStore();
        store.write("t1", "s1", Map.of("k", "v"), Instant.now());
        store.clear();
        assertThat(store.count("t1", "s1")).isZero();
        assertThat(store.trend("t1", "s1", null, null, TrendBucket.Granularity.HOUR)).isEmpty();
        assertThat(store.countByDimension("t1", "s1", "k", null, null)).isEmpty();
    }
}
