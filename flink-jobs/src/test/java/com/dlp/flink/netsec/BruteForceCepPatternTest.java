package com.dlp.flink.netsec;

import com.dlp.flink.cep.SingleMatchToAlert;
import com.dlp.flink.test.CollectSink;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.model.Alert;
import org.apache.flink.cep.CEP;
import org.apache.flink.cep.pattern.Pattern;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.api.windowing.time.Time;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BruteForce CEP 模式实测（真 Flink MiniCluster，方案 A）。
 * 复用 {@link BruteForceCondition} + CEP {@code times(n).within(window)} + {@link SingleMatchToAlert}，
 * 验证：同 key 达阈值出 1 条 Alert，不足不出。
 */
class BruteForceCepPatternTest {

    private static final long BASE = Instant.parse("2024-01-01T01:00:00Z").toEpochMilli();

    private static NetworkEvent ev(long ts, int dstPort) {
        return new NetworkEvent("t1", "e-" + ts, "asset-1", "10.0.0.1", "10.0.0.2",
                dstPort, 54321, "tcp", ts);
    }

    @BeforeEach
    void reset() {
        CollectSink.reset();
    }

    @Test
    void firesAlertWhenThresholdMetWithinWindow() throws Exception {
        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
        env.setParallelism(1);
        com.dlp.flink.FlinkTypeConfig.configure(env);

        DataStream<NetworkEvent> src = env.fromElements(ev(BASE, 22), ev(BASE + 1000, 22), ev(BASE + 2000, 22))
                .assignTimestampsAndWatermarks(
                        org.apache.flink.api.common.eventtime.WatermarkStrategy
                                .<NetworkEvent>forMonotonousTimestamps()
                                .withTimestampAssigner((e, ts) -> e.timestamp));

        Pattern<NetworkEvent, ?> pattern = Pattern.<NetworkEvent>begin("e")
                .where(new BruteForceCondition(Set.of(22)))
                .times(3)
                .within(Time.minutes(5));

        CEP.pattern(src.keyBy(e -> e.tenantId + "|" + e.assetId + "|" + e.dstPort), pattern)
                .process(new SingleMatchToAlert<>(e -> Alerts.of(
                        e.tenantId, BruteForceDetector.RULE_ID, "network", AlertSeverity.HIGH, 70,
                        e.eventId, e.assetId + ":" + e.dstPort, e.timestamp / 300_000L)))
                .addSink(new CollectSink<>());

        env.execute("bruteforce-cep-test");

        List<Alert> out = CollectSink.values();
        assertThat(out).hasSize(1);
        assertThat(out.get(0).ruleId()).isEqualTo(BruteForceDetector.RULE_ID);
        assertThat(out.get(0).tenantId()).isEqualTo("t1");
    }

    @Test
    void noAlertBelowThreshold() throws Exception {
        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
        env.setParallelism(1);
        com.dlp.flink.FlinkTypeConfig.configure(env);

        DataStream<NetworkEvent> src = env.fromElements(ev(BASE, 22), ev(BASE + 1000, 22))
                .assignTimestampsAndWatermarks(
                        org.apache.flink.api.common.eventtime.WatermarkStrategy
                                .<NetworkEvent>forMonotonousTimestamps()
                                .withTimestampAssigner((e, ts) -> e.timestamp));

        Pattern<NetworkEvent, ?> pattern = Pattern.<NetworkEvent>begin("e")
                .where(new BruteForceCondition(Set.of(22)))
                .times(3)
                .within(Time.minutes(5));

        CEP.pattern(src.keyBy(e -> e.tenantId + "|" + e.assetId + "|" + e.dstPort), pattern)
                .process(new SingleMatchToAlert<>(e -> Alerts.of(
                        e.tenantId, BruteForceDetector.RULE_ID, "network", AlertSeverity.HIGH, 70,
                        e.eventId, e.assetId + ":" + e.dstPort, e.timestamp / 300_000L)))
                .addSink(new CollectSink<>());

        env.execute("bruteforce-cep-test-below");

        assertThat(CollectSink.<Alert>values()).isEmpty();
    }
}
