package com.dlp.flink.ueba;

import com.dlp.flink.test.CollectSink;
import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.EntityRiskScoreUpdate;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * RiskScoreAccumulator 真 Flink 状态实测（方案 A）。
 * 验证 {@link org.apache.flink.api.common.state.ValueState} 跨事件累积 + clamp + 按 key 隔离。
 * （纯数学静态方法由 {@link RiskScoreAccumulatorTest} 覆盖，此处验 Flink 状态接线。）
 */
class RiskScoreAccumulatorStateTest {

    private static final long HALF_LIFE_MS = 6 * 3_600_000L; // 6h

    private static AnomalyEvent anomaly(String tenant, String entity, double z) {
        return new AnomalyEvent(tenant, EntityType.ASSET, entity, "event_count", z, "baseline", System.currentTimeMillis());
    }

    @BeforeEach
    void reset() {
        CollectSink.reset();
    }

    @Test
    void accumulatesAcrossEventsViaValueState() throws Exception {
        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
        env.setParallelism(1);
        com.dlp.flink.FlinkTypeConfig.configure(env);

        // 同实体两条异常：z=3（→30）, z=4（→ 30*decay≈30 + 40 ≈ 70）
        DataStream<AnomalyEvent> src = env.fromElements(
                anomaly("t1", "host-1", 3.0),
                anomaly("t1", "host-1", 4.0));

        src.keyBy(a -> UebaKeys.riskKey(a.tenantId(), a.entityId()))
                .process(new RiskScoreAccumulator(2.0, HALF_LIFE_MS))
                .addSink(new CollectSink<>());

        env.execute("risk-state-test");

        List<EntityRiskScoreUpdate> out = CollectSink.values();
        assertThat(out).hasSize(2);
        // 两条都属同一实体
        assertThat(out).allMatch(u -> "host-1".equals(u.entityId()) && "t1".equals(u.tenantId()));
        double first = out.get(0).riskScore();
        double second = out.get(1).riskScore();
        // 累积证明：second 明显大于 first + 第二次贡献（40），即状态跨事件保留
        assertThat(first).isBetween(25.0, 35.0);
        assertThat(second).isGreaterThan(first + 35.0); // 30*decay(~1)+40 ≈ 70 >> 40
        assertThat(second).isLessThanOrEqualTo(100.0);
    }

    @Test
    void keyedIsolationBetweenEntities() throws Exception {
        StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
        env.setParallelism(1);
        com.dlp.flink.FlinkTypeConfig.configure(env);

        DataStream<AnomalyEvent> src = env.fromElements(
                anomaly("t1", "host-A", 3.0),
                anomaly("t1", "host-B", 4.0));

        src.keyBy(a -> UebaKeys.riskKey(a.tenantId(), a.entityId()))
                .process(new RiskScoreAccumulator(2.0, HALF_LIFE_MS))
                .addSink(new CollectSink<>());

        env.execute("risk-isolation-test");

        List<EntityRiskScoreUpdate> out = CollectSink.values();
        assertThat(out).hasSize(2);
        assertThat(out).extracting(EntityRiskScoreUpdate::entityId)
                .containsExactlyInAnyOrder("host-A", "host-B");
        // 各实体首次累积：host-A z=3 →≈30，host-B z=4 →≈40（互不串扰）
        EntityRiskScoreUpdate a = out.stream().filter(u -> "host-A".equals(u.entityId())).findFirst().orElseThrow();
        EntityRiskScoreUpdate b = out.stream().filter(u -> "host-B".equals(u.entityId())).findFirst().orElseThrow();
        assertThat(a.riskScore()).isBetween(25.0, 35.0);
        assertThat(b.riskScore()).isBetween(35.0, 45.0);
    }
}
