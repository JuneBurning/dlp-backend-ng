package com.dlp.flink.ueba;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * 测试 RiskScoreAccumulator 的纯数学（衰减/贡献/clamp），不经 Flink 状态。
 */
class RiskScoreAccumulatorTest {

    private static final long HALF_LIFE_MS = 6 * 3_600_000L; // 6h

    @Test
    void contributionScalesWithZCapped() {
        assertThat(RiskScoreAccumulator.contribution(0)).isEqualTo(0.0);
        assertThat(RiskScoreAccumulator.contribution(2.0)).isEqualTo(20.0);
        assertThat(RiskScoreAccumulator.contribution(5.0)).isEqualTo(50.0);
        assertThat(RiskScoreAccumulator.contribution(9.0)).isEqualTo(50.0); // 上限
    }

    @Test
    void clampRiskBounds() {
        assertThat(RiskScoreAccumulator.clampRisk(150)).isEqualTo(100.0);
        assertThat(RiskScoreAccumulator.clampRisk(-5)).isZero();
        assertThat(RiskScoreAccumulator.clampRisk(42)).isEqualTo(42.0);
    }

    @Test
    void noHistoryOrNoTimestampMeansNoDecay() {
        assertThat(RiskScoreAccumulator.decayed(null, 100L, 0L, HALF_LIFE_MS)).isZero();
        // 有风险但无 lastDecayTs → 不衰减（保留原值）
        assertThat(RiskScoreAccumulator.decayed(80.0, 100L, null, HALF_LIFE_MS)).isEqualTo(80.0);
        assertThat(RiskScoreAccumulator.decayed(80.0, 100L, 0L, HALF_LIFE_MS)).isEqualTo(80.0);
    }

    @Test
    void decaysByHalfOverOneHalfLife() {
        long lastDecay = 1_000L;
        long now = lastDecay + HALF_LIFE_MS; // 经过一个半衰期
        double result = RiskScoreAccumulator.decayed(100.0, now, lastDecay, HALF_LIFE_MS);
        assertThat(result).isCloseTo(50.0, within(1e-6));
    }

    @Test
    void accumulationSequenceWithDecay() {
        // 起点 0；异常 z=3（contribution=30），即时累积 → 30（lastDecay=0 视为从未衰减，risk 0 不衰减）
        long t0 = 1_000L;
        double risk = RiskScoreAccumulator.decayed(0.0, t0, 0L, HALF_LIFE_MS);
        risk = RiskScoreAccumulator.clampRisk(risk + RiskScoreAccumulator.contribution(3.0));
        assertThat(risk).isEqualTo(30.0);

        // 一个半衰期后又一异常 z=4（contribution=40）：30 衰减到 15 + 40 = 55
        long t1 = t0 + HALF_LIFE_MS;
        risk = RiskScoreAccumulator.decayed(risk, t1, t0, HALF_LIFE_MS);
        risk = RiskScoreAccumulator.clampRisk(risk + RiskScoreAccumulator.contribution(4.0));
        assertThat(risk).isEqualTo(55.0);
    }

    @Test
    void capsAt100() {
        // 多个大异常累积后 clamp 到 100（近乎无衰减：每次 lastDecay 紧跟前一次 now）
        double risk = 0;
        long t = 1_000L;
        for (int i = 0; i < 5; i++) {
            risk = RiskScoreAccumulator.decayed(risk, t, t - 1, HALF_LIFE_MS); // 1ms 间隔，几乎不衰减
            risk = RiskScoreAccumulator.clampRisk(risk + RiskScoreAccumulator.contribution(5.0)); // +50 每次
            t += 1;
        }
        assertThat(risk).isEqualTo(100.0);
    }
}
