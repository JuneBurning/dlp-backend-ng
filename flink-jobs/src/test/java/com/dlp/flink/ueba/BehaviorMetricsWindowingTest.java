package com.dlp.flink.ueba;

import com.dlp.flink.test.CollectSink;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.api.windowing.assigners.TumblingEventTimeWindows;
import org.apache.flink.streaming.api.windowing.time.Time;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 多度量窗口聚合实测（真 Flink MiniCluster，方案 A）。
 * 验证 {@link BehaviorMetricsAggregateFunction} + {@link EntityMetricsWindowFunction} 在真 Flink
 * 事件时间窗口中正确产出 {@link EntityMetrics}。（{@link BehaviorMetricsAcc} 纯逻辑由 {@link BehaviorMetricsAccTest} 覆盖。）
 */
class BehaviorMetricsWindowingTest {

    private static final long BASE = Instant.parse("2024-01-01T01:00:00Z").toEpochMilli();

    private static TelemetryEvent ev(long ts, String action) {
        return new TelemetryEvent("e-" + ts, "t1", Channel.NETWORK, Instant.ofEpochMilli(ts),
                new TelemetryEvent.EventSource("agent-1", "host-1", null, null),
                java.util.Map.of("action", action), java.util.Map.of("asset_id", "host-1"));
    }

    @BeforeEach
    void reset() {
        CollectSink.reset();
    }

    @Test
    void emitsPerWindowEntityMetrics() throws Exception {
        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
        env.setParallelism(1);
        com.dlp.flink.FlinkTypeConfig.configure(env);

        // 第 0 分钟 3 个事件，第 1 分钟 1 个事件（同一实体）
        DataStream<TelemetryEvent> src = env.fromElements(
                        ev(BASE, "A"), ev(BASE + 30_000, "B"), ev(BASE + 40_000, "A"),
                        ev(BASE + 70_000, "C"))
                .assignTimestampsAndWatermarks(
                        org.apache.flink.api.common.eventtime.WatermarkStrategy
                                .<TelemetryEvent>forMonotonousTimestamps()
                                .withTimestampAssigner((e, ts) -> e.timestamp().toEpochMilli()));

        src.keyBy(UebaKeys::entityKeyOf)
                .window(TumblingEventTimeWindows.of(Time.minutes(1)))
                .aggregate(new BehaviorMetricsAggregateFunction(), new EntityMetricsWindowFunction())
                .addSink(new CollectSink<>());

        env.execute("metrics-windowing-test");

        List<EntityMetrics> out = CollectSink.values();
        assertThat(out).hasSize(2); // 两个 1 分钟窗口
        out.sort(Comparator.comparing(EntityMetrics::windowEnd));

        // 窗口0（3 事件，单桶）：event_count mean=3 stddev=0 latest=3；distinct_action=2
        Map<String, MetricStat> w0 = out.get(0).metrics();
        assertThat(w0.get("event_count").mean()).isEqualTo(3.0);
        assertThat(w0.get("event_count").stddev()).isZero();
        assertThat(w0.get("distinct_action").mean()).isEqualTo(2.0);
        assertThat(w0.get("file_access_count").mean()).isZero(); // 无 FILE 事件

        // 窗口1（1 事件）：event_count mean=1
        Map<String, MetricStat> w1 = out.get(1).metrics();
        assertThat(w1.get("event_count").mean()).isEqualTo(1.0);
    }
}
