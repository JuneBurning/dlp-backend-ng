package com.dlp.flink.netsec;

import com.dlp.flink.config.JobConfig;
import com.dlp.flink.io.KafkaEndpoints;
import com.dlp.platform.common.model.TelemetryEvent;
import org.apache.flink.connector.kafka.source.KafkaSource;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 共享网络事件流（移植自 secbrain {@code KafkaDataStream} 单例模式）。
 *
 * <p>多个 {@code @CepModule} 检测器复用同一 raw-events-network Kafka 源 → NetworkEvent 流，
 * 避免每个检测器各起一份消费者。按 env 身份缓存。
 */
public final class NetworkStreams {

    private static final ConcurrentHashMap<Integer, DataStream<NetworkEvent>> CACHE = new ConcurrentHashMap<>();

    private NetworkStreams() {
    }

    public static DataStream<NetworkEvent> networkEvents(StreamExecutionEnvironment env, JobConfig cfg) {
        int key = System.identityHashCode(env);
        return CACHE.computeIfAbsent(key, k -> build(env, cfg));
    }

    private static DataStream<NetworkEvent> build(StreamExecutionEnvironment env, JobConfig cfg) {
        KafkaSource<TelemetryEvent> source = KafkaEndpoints.rawEventsSource(
                cfg.bootstrap(), cfg.rawTopics(), cfg.groupId() + "-netsec");
        DataStream<TelemetryEvent> raw = env.fromSource(
                source, KafkaEndpoints.telemetryWatermarks(Duration.ofMinutes(1)), "raw-events-network");
        return raw
                .flatMap(new NetworkEventExtractor())
                .name("network-event-extract")
                .uid("network-event-extract");
    }
}
