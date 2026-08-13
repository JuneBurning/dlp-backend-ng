package com.dlp.flink.ueba;

import com.dlp.flink.cep.annotation.CepModule;
import com.dlp.flink.config.JobConfig;
import com.dlp.flink.io.KafkaEndpoints;
import com.dlp.platform.common.model.BaselineUpdate;
import com.dlp.platform.common.model.EntityRiskScoreUpdate;
import com.dlp.platform.common.model.PeerDeviationUpdate;
import com.dlp.platform.common.model.TelemetryEvent;
import org.apache.flink.api.common.functions.FlatMapFunction;
import org.apache.flink.connector.kafka.sink.KafkaSink;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.api.windowing.assigners.SlidingEventTimeWindows;
import org.apache.flink.streaming.api.windowing.time.Time;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;

/**
 * UEBA 在线引擎（按 design.md §3.6 丰富化）：多度量基线 + 同类群体偏离 + 在线滚动风险分。
 *
 * <p>单作业内三段流水线，共享 raw-events 流，内部异常流走 DataStream 分支（不入 Kafka 往返）：
 * <pre>
 * raw → keyBy(entity) → 滑动窗 → 多度量聚合 → EntityMetrics
 *   ├─ per-metric BaselineUpdate ─────────► ueba-baselines            (#1)
 *   ├─ 高 z 基线异常 AnomalyEvent ─────────┐
 *   └─ per-entity-metric-mean → keyBy(cohort) → 窗 → 群体偏离
 *        ├─ PeerDeviationUpdate ─────────► ueba-peer-deviations       (#2)
 *        └─ 高 z 群体异常 AnomalyEvent ───┤
 *                                          AnomalyEvent 流
 *        → keyBy(tenant:entityId) → RiskScoreAccumulator(衰减累积)
 *        → EntityRiskScoreUpdate ─────────► ueba-risk-scores          (#4)
 * </pre>
 */
@CepModule
public class UebaEngineModule implements com.dlp.flink.cep.CepModuleInterface {

    private static final Logger log = LoggerFactory.getLogger(UebaEngineModule.class);

    @Override
    public void registerCEP(StreamExecutionEnvironment env, String jobName) {
        JobConfig cfg = JobConfig.load();
        double zThreshold = cfg.uebaAnomalyZThreshold();
        long halfLifeMs = cfg.uebaRiskHalfLifeHours() * 3_600_000L;
        String bootstrap = cfg.bootstrap();

        DataStream<TelemetryEvent> raw = env.fromSource(
                KafkaEndpoints.rawEventsSource(bootstrap, cfg.rawTopics(), cfg.groupId() + "-ueba"),
                KafkaEndpoints.telemetryWatermarks(Duration.ofMinutes(1)),
                "raw-events-ueba");

        // ---- 多度量实体窗口 ----
        DataStream<EntityMetrics> entityMetrics = raw
                .filter(e -> UebaKeys.entityKeyOf(e) != null)
                .keyBy(UebaKeys::entityKeyOf)
                .window(SlidingEventTimeWindows.of(Time.hours(1), Time.minutes(5)))
                .aggregate(new BehaviorMetricsAggregateFunction(), new EntityMetricsWindowFunction())
                .name("ueba-entity-metrics").uid("ueba-entity-metrics");

        // ---- #1 多度量基线 ----
        DataStream<BaselineUpdate> baselineUpdates = entityMetrics
                .flatMap((FlatMapFunction<EntityMetrics, BaselineUpdate>) (m, out) -> m.metrics().forEach(
                        (metric, stat) -> out.collect(new BaselineUpdate(
                                m.tenantId(), m.entityType(), m.entityId(), metric,
                                stat.mean(), stat.stddev(), stat.sampleCount(), stat.latestValue(), m.windowEnd()))))
                .name("ueba-baseline-emit").uid("ueba-baseline-emit");

        // ---- 基线高偏离异常 ----
        DataStream<AnomalyEvent> baselineAnomalies = entityMetrics
                .flatMap((FlatMapFunction<EntityMetrics, AnomalyEvent>) (m, out) -> {
                    long ts = m.windowEnd().toEpochMilli();
                    m.metrics().forEach((metric, stat) -> {
                        if (stat.stddev() > 0) {
                            double z = Math.abs(stat.latestValue() - stat.mean()) / stat.stddev();
                            if (z >= zThreshold) {
                                out.collect(new AnomalyEvent(m.tenantId(), m.entityType(), m.entityId(),
                                        metric, z, "baseline", ts));
                            }
                        }
                    });
                }).name("ueba-baseline-anomaly").uid("ueba-baseline-anomaly");

        // ---- 每实体每度量均值（群体窗口输入）----
        DataStream<EntityMetricMean> metricMeans = entityMetrics
                .flatMap((FlatMapFunction<EntityMetrics, EntityMetricMean>) (m, out) -> m.metrics().forEach(
                        (metric, stat) -> out.collect(new EntityMetricMean(
                                m.tenantId(), m.entityType(), m.entityId(), metric, stat.mean(), m.windowEnd()))))
                .name("ueba-metric-mean").uid("ueba-metric-mean");

        // ---- #2 同类群体偏离 ----
        DataStream<PeerDeviationUpdate> peerDeviations = metricMeans
                .keyBy(m -> UebaKeys.cohortKey(m.tenantId(), m.entityType(), m.metric()))
                .window(SlidingEventTimeWindows.of(Time.hours(1), Time.minutes(5)))
                .process(new PeerDeviationWindowFunction())
                .name("ueba-peer-deviation").uid("ueba-peer-deviation");

        // ---- 群体高偏离异常 ----
        DataStream<AnomalyEvent> peerAnomalies = peerDeviations
                .flatMap((FlatMapFunction<PeerDeviationUpdate, AnomalyEvent>) (p, out) -> {
                    if (p.z() >= zThreshold) {
                        out.collect(new AnomalyEvent(p.tenantId(), p.entityType(), p.entityId(),
                                p.metric(), p.z(), "peer", p.windowEnd().toEpochMilli()));
                    }
                }).name("ueba-peer-anomaly").uid("ueba-peer-anomaly");

        // ---- #4 在线滚动风险分 ----
        DataStream<EntityRiskScoreUpdate> riskScores = baselineAnomalies
                .union(peerAnomalies)
                .keyBy(a -> UebaKeys.riskKey(a.tenantId(), a.entityId()))
                .process(new RiskScoreAccumulator(zThreshold, halfLifeMs))
                .name("ueba-risk-score").uid("ueba-risk-score");

        // ---- 三个外部产出汇 ----
        KafkaSink<BaselineUpdate> baselineSink = KafkaEndpoints.baselineSink(bootstrap);
        baselineUpdates.sinkTo(baselineSink).name("ueba-baselines-sink").uid("ueba-baselines-sink");
        KafkaSink<PeerDeviationUpdate> peerSink = KafkaEndpoints.peerDeviationSink(bootstrap);
        peerDeviations.sinkTo(peerSink).name("ueba-peer-deviations-sink").uid("ueba-peer-deviations-sink");
        KafkaSink<EntityRiskScoreUpdate> riskSink = KafkaEndpoints.riskScoreSink(bootstrap);
        riskScores.sinkTo(riskSink).name("ueba-risk-scores-sink").uid("ueba-risk-scores-sink");

        log.info("UEBA 引擎已注册：zThreshold={} halfLifeMs={}", zThreshold, halfLifeMs);
    }
}
