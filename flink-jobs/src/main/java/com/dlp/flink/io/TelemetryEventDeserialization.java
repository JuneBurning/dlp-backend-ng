package com.dlp.flink.io;

import com.dlp.platform.common.model.TelemetryEvent;
import org.apache.flink.api.common.serialization.DeserializationSchema;
import org.apache.flink.api.common.typeinfo.TypeInformation;

import java.io.IOException;

/**
 * Kafka raw-events-* value 反序列化：byte[]（信封）→ {@link TelemetryEvent}。
 *
 * <p>线格式：{@link Envelope}（与 {@code KafkaEventBus} 一致）。payload 子树还原为 TelemetryEvent record。
 * 坏消息不抛致命异常以避免阻塞算子：返回 null（下游可过滤）。
 */
public class TelemetryEventDeserialization implements DeserializationSchema<TelemetryEvent> {

    @Override
    public TelemetryEvent deserialize(byte[] message) {
        if (message == null || message.length == 0) {
            return null;
        }
        try {
            Envelope env = JsonCodecs.readEnvelope(message);
            if (env.payload() == null || env.type() == null) {
                return null;
            }
            return JsonCodecs.treeToValue(env.payload(), TelemetryEvent.class);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public boolean isEndOfStream(TelemetryEvent nextElement) {
        return false;
    }

    @Override
    public TypeInformation<TelemetryEvent> getProducedType() {
        return TypeInformation.of(TelemetryEvent.class);
    }
}
