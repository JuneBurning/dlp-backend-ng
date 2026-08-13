package com.dlp.flink.ueba;

import com.dlp.platform.common.model.EntityRiskScoreUpdate;
import org.apache.flink.api.common.state.ValueState;
import org.apache.flink.api.common.state.ValueStateDescriptor;
import org.apache.flink.configuration.Configuration;
import org.apache.flink.streaming.api.functions.KeyedProcessFunction;
import org.apache.flink.util.Collector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

/**
 * 在线滚动风险评分（KeyedProcessFunction，key=tenant:entityId）。
 *
 * <p>消费基线/群体偏离异常（{@link AnomalyEvent}），按实体累积风险分并指数衰减：
 * 每次异常 {@code risk = risk*decay(elapsed) + contribution(z)}，clamp 0-100，产出 {@link EntityRiskScoreUpdate}。
 * design.md §3.6 风险模型支柱（在线风险评分）。惰性衰减：无新异常时不发（v1）。
 */
public class RiskScoreAccumulator extends KeyedProcessFunction<String, AnomalyEvent, EntityRiskScoreUpdate> {

    private static final Logger log = LoggerFactory.getLogger(RiskScoreAccumulator.class);
    private static final double LN2 = Math.log(2);
    private static final double MAX_Z = 5.0;
    private static final double CONTRIBUTION_UNIT = 10.0; // z=2→20, z=5→50

    private final double zThreshold;
    private final long halfLifeMs;

    private transient ValueState<Double> riskState;
    private transient ValueState<Long> lastDecayTsState;

    public RiskScoreAccumulator(double zThreshold, long halfLifeMs) {
        this.zThreshold = zThreshold;
        this.halfLifeMs = halfLifeMs;
    }

    @Override
    public void open(Configuration parameters) {
        riskState = getRuntimeContext().getState(new ValueStateDescriptor<>("ueba-risk-score", Double.class));
        lastDecayTsState = getRuntimeContext().getState(new ValueStateDescriptor<>("ueba-risk-decay-ts", Long.class));
    }

    @Override
    public void processElement(AnomalyEvent event, KeyedProcessFunction<String, AnomalyEvent, EntityRiskScoreUpdate>.Context ctx,
                               Collector<EntityRiskScoreUpdate> out) {
        try {
            long now = ctx.timerService().currentProcessingTime();
            double risk = decayed(riskState.value(), now, lastDecayTsState.value(), halfLifeMs);
            risk += contribution(event.zScore());
            risk = clampRisk(risk);
            riskState.update(risk);
            lastDecayTsState.update(now);
            out.collect(new EntityRiskScoreUpdate(event.tenantId(), event.entityType(), event.entityId(),
                    risk, Instant.ofEpochMilli(now)));
        } catch (Exception e) {
            log.warn("风险评分累积失败 key={}: {}", ctx.getCurrentKey(), e.getMessage());
        }
    }

    /** 衰减既有风险分（无历史或无时间戳 → 0）。 */
    static double decayed(Double currentRisk, long now, Long lastDecayTs, long halfLifeMs) {
        if (currentRisk == null || currentRisk <= 0 || lastDecayTs == null || lastDecayTs <= 0 || halfLifeMs <= 0) {
            return currentRisk == null ? 0 : currentRisk;
        }
        long elapsed = Math.max(0, now - lastDecayTs);
        double decay = Math.exp(-LN2 * elapsed / halfLifeMs); // 半衰期衰减
        return currentRisk * decay;
    }

    /** 单次异常贡献：clamp(z,0,5)*10（z=2→20，z≥5→50）。 */
    static double contribution(double z) {
        return Math.max(0, Math.min(z, MAX_Z)) * CONTRIBUTION_UNIT;
    }

    static double clampRisk(double v) {
        return Math.max(0, Math.min(100, v));
    }
}
