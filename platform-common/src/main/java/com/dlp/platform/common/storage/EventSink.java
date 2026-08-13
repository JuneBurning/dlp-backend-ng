package com.dlp.platform.common.storage;

import com.dlp.platform.common.model.TelemetryEvent;

/**
 * 遥测事件持久化接缝（at-least-once，Req 14）。
 * 流处理消费者在 ack 后调用 persist，5 秒内至少落地一个目标存储。
 * 抽象接缝：内存实现为默认兜底，真实实现对接 ES/ClickHouse。
 */
public interface EventSink {

    /**
     * 持久化单条遥测事件。
     *
     * @return true 成功落地；false 失败（由调用方进入死信队列重试）
     */
    boolean persist(TelemetryEvent event);
}
