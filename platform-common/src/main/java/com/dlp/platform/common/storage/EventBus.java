package com.dlp.platform.common.storage;

import java.util.function.Consumer;

/**
 * 事件总线（Kafka 抽象）。解耦采集与处理的中央消息通道。
 * publish 写入对应 Topic；subscribe 订阅 Topic。tenantId 贯穿分区键（Req 13.4）。
 * 抽象接缝：内存实现为默认兜底，真实实现对接 Kafka。
 */
public interface EventBus {

    /** 发布消息到指定 Topic。key 用作分区键（通常含 tenantId）。 */
    void publish(String topic, String tenantId, String key, Object payload);

    /** 订阅 Topic，收到消息时回调。 */
    void subscribe(String topic, Consumer<EventBusMessage> listener);
}
