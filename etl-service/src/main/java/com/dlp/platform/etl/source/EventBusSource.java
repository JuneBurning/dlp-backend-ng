package com.dlp.platform.etl.source;

import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.etl.handler.EtlHandler;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 事件驱动源：订阅 {@link Topics#EXTERNAL_EVENTS} topic，收到消息即 push 进 {@link EtlHandler}。
 * <p>双触发模型之一（事件驱动）；与 {@code EtlScheduler}（定时批量）互补。
 * 借鉴 secbrain data-etl {@code KafkaLogConsumer} 的"消费即处理"模式，但用平台 EventBus 抽象替代直接 Kafka。
 */
@Component
public class EventBusSource implements Source {

    private static final Logger log = LoggerFactory.getLogger(EventBusSource.class);

    private final EventBus eventBus;
    private final EtlHandler handler;

    public EventBusSource(EventBus eventBus, EtlHandler handler) {
        this.eventBus = eventBus;
        this.handler = handler;
    }

    @PostConstruct
    @Override
    public void start() {
        eventBus.subscribe(Topics.EXTERNAL_EVENTS, this::onMessage);
        log.info("[EventBusSource] 已订阅 {}", Topics.EXTERNAL_EVENTS);
    }

    @Override
    public void stop() {
        // InMemoryEventBus 无显式反注册；Spring 上下文销毁即止
    }

    @Override
    public String type() {
        return "EVENTBUS";
    }

    private void onMessage(EventBusMessage message) {
        String raw = message.payload() instanceof String s ? s : String.valueOf(message.payload());
        handler.ingest(raw, type(), message.tenantId());
    }
}
