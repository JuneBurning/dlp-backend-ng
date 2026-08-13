package com.dlp.flink.io;

import org.apache.flink.connector.kafka.sink.KafkaRecordSerializationSchema;
import org.apache.kafka.clients.producer.ProducerRecord;

import java.util.function.Function;

/**
 * 通用 Envelope 信封序列化器：把任意 payload 封装为 {@link Envelope}（与 {@code KafkaEventBus} 线格式一致），
 * key=tenantId（分区键，Req 13.4），发往指定 topic。
 *
 * @param <T>      payload 类型
 * @param topic    目标 topic
 * @param tenantOf 从 payload 提取 tenantId 的函数
 */
public class EnvelopeKafkaRecordSerializer<T> implements KafkaRecordSerializationSchema<T> {

    private final String topic;
    private final Function<T, String> tenantOf;

    public EnvelopeKafkaRecordSerializer(String topic, Function<T, String> tenantOf) {
        this.topic = topic;
        this.tenantOf = tenantOf;
    }

    @Override
    public ProducerRecord<byte[], byte[]> serialize(T element,
                                                     KafkaRecordSerializationSchema.KafkaSinkContext context,
                                                     Long timestamp) {
        String tenantId = tenantOf.apply(element);
        byte[] key = tenantId == null ? null : tenantId.getBytes();
        byte[] value = JsonCodecs.writeEnvelope(element, tenantId == null ? "" : tenantId);
        return new ProducerRecord<>(topic, key, value);
    }
}
