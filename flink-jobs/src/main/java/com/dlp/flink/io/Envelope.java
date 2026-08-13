package com.dlp.flink.io;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 事件总线信封（与 platform-common {@code KafkaEventBus.Envelope} 字段完全一致）。
 *
 * <p>flink-jobs 不引入 Spring/spring-kafka，故在此复制 4 字段 record 以保证与
 * {@code KafkaEventBus} 的线格式逐字节兼容（JSON 序列化字段名/顺序/类型一致）。
 * 下游 KafkaEventBus 订阅者据此 {@code instanceof Alert / BaselineUpdate} 反序列化照常生效。
 *
 * @param tenantId    租户（贯穿分区键，Req 13.4）
 * @param type        payload 运行时类型全限定名（如 {@code com.dlp.platform.common.model.Alert}）
 * @param payload     payload 的 JSON 树
 * @param publishedAt ISO-8601 发布时间
 */
public record Envelope(String tenantId, String type, JsonNode payload, String publishedAt) {
}
