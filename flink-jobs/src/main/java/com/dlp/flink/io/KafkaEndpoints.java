package com.dlp.flink.io;

import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.BaselineUpdate;
import com.dlp.platform.common.model.EntityRiskScoreUpdate;
import com.dlp.platform.common.model.PeerDeviationUpdate;
import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.Topics;
import org.apache.flink.api.common.eventtime.WatermarkStrategy;
import org.apache.flink.connector.base.DeliveryGuarantee;
import org.apache.flink.connector.kafka.sink.KafkaSink;
import org.apache.flink.connector.kafka.source.KafkaSource;
import org.apache.flink.connector.kafka.source.enumerator.initializer.OffsetsInitializer;

import java.time.Duration;
import java.util.List;
import java.util.function.Function;

/**
 * Kafka 端点构建器：raw-events-* 源、policy-updates 源、alert-events / ueba-baselines 汇。
 *
 * <p>所有源/汇均使用与 {@code KafkaEventBus} 一致的 {@link Envelope} 信封线格式，
 * 保证 flink-jobs 与 Spring 侧消费者/生产者无缝互通。
 */
public final class KafkaEndpoints {

    /** 默认乱序容忍（UEBA 基线/CEP 窗口用，可被调用方覆盖）。 */
    public static final Duration DEFAULT_OUT_OF_ORDERNESS = Duration.ofMinutes(1);

    private KafkaEndpoints() {
    }

    /** raw-events-{channel} 多通道源（value = TelemetryEvent 信封）。 */
    public static KafkaSource<TelemetryEvent> rawEventsSource(String bootstrap, List<String> topics, String groupId) {
        return KafkaSource.<TelemetryEvent>builder()
                .setBootstrapServers(bootstrap)
                .setTopics(topics)
                .setGroupId(groupId)
                .setStartingOffsets(OffsetsInitializer.earliest())
                .setValueOnlyDeserializer(new TelemetryEventDeserialization())
                .build();
    }

    /** policy-updates 源（广播规则热加载）。 */
    public static KafkaSource<Policy> policySource(String bootstrap, String groupId) {
        return KafkaSource.<Policy>builder()
                .setBootstrapServers(bootstrap)
                .setTopics(Topics.POLICY_UPDATES)
                .setGroupId(groupId)
                .setStartingOffsets(OffsetsInitializer.earliest())
                .setValueOnlyDeserializer(new PolicyDeserialization())
                .build();
    }

    /** alert-events 汇（Alert 信封）。 */
    public static KafkaSink<Alert> alertSink(String bootstrap) {
        return envelopeSink(bootstrap, Topics.ALERT_EVENTS, Alert::tenantId);
    }

    /** ueba-baselines 汇（BaselineUpdate 信封）。 */
    public static KafkaSink<BaselineUpdate> baselineSink(String bootstrap) {
        return envelopeSink(bootstrap, Topics.UEBA_BASELINES, BaselineUpdate::tenantId);
    }

    /** ueba-peer-deviations 汇（PeerDeviationUpdate 信封）。 */
    public static KafkaSink<PeerDeviationUpdate> peerDeviationSink(String bootstrap) {
        return envelopeSink(bootstrap, Topics.UEBA_PEER_DEVIATIONS, PeerDeviationUpdate::tenantId);
    }

    /** ueba-risk-scores 汇（EntityRiskScoreUpdate 信封）。 */
    public static KafkaSink<EntityRiskScoreUpdate> riskScoreSink(String bootstrap) {
        return envelopeSink(bootstrap, Topics.UEBA_RISK_SCORES, EntityRiskScoreUpdate::tenantId);
    }

    /** 通用 Envelope 汇构建。 */
    public static <T> KafkaSink<T> envelopeSink(String bootstrap, String topic, Function<T, String> tenantOf) {
        return KafkaSink.<T>builder()
                .setBootstrapServers(bootstrap)
                .setRecordSerializer(new EnvelopeKafkaRecordSerializer<>(topic, tenantOf))
                .setDeliverGuarantee(DeliveryGuarantee.AT_LEAST_ONCE)
                .build();
    }

    /** 事件时间水位（基于 TelemetryEvent.timestamp）。 */
    public static WatermarkStrategy<TelemetryEvent> telemetryWatermarks(Duration outOfOrderness) {
        return WatermarkStrategy.<TelemetryEvent>forBoundedOutOfOrderness(outOfOrderness)
                .withTimestampAssigner((event, ts) -> event.timestamp().toEpochMilli());
    }
}
