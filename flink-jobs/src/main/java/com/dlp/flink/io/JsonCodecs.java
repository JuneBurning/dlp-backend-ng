package com.dlp.flink.io;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * Flink 侧 JSON 编解码器（单例）。
 *
 * <p>配置与 Spring Boot {@code KafkaEventBus} 的 ObjectMapper 对齐：
 * 注册 {@link JavaTimeModule}、关闭 WRITE_DATES_AS_TIMESTAMPS，使 {@code Instant} 字段
 * （TelemetryEvent.timestamp / BaselineUpdate.windowEnd / Envelope.publishedAt）以 ISO-8601 文本落盘，
 * 与 Spring 侧线格式一致。
 */
public final class JsonCodecs {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private JsonCodecs() {
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }

    /** 将 byte[]（Kafka value）反序列化为信封。 */
    public static Envelope readEnvelope(byte[] bytes) {
        try {
            return MAPPER.readValue(bytes, Envelope.class);
        } catch (Exception e) {
            throw new IllegalStateException("Envelope 反序列化失败: " + e.getMessage(), e);
        }
    }

    /** 信封 payload JSON 树 → 指定类型实例。 */
    public static <T> T treeToValue(JsonNode node, Class<T> type) {
        try {
            return MAPPER.treeToValue(node, type);
        } catch (Exception e) {
            throw new IllegalStateException("payload 反序列化失败 (" + type.getName() + "): " + e.getMessage(), e);
        }
    }

    /** 将任意 payload 封装为信封并序列化为 byte[]。 */
    public static byte[] writeEnvelope(Object payload, String tenantId) {
        try {
            Envelope env = new Envelope(tenantId, payload.getClass().getName(),
                    MAPPER.valueToTree(payload), java.time.Instant.now().toString());
            return MAPPER.writeValueAsBytes(env);
        } catch (Exception e) {
            throw new IllegalStateException("Envelope 序列化失败: " + e.getMessage(), e);
        }
    }
}
