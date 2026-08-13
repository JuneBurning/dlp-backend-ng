package com.dlp.platform.stream.persistence;

import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.DlqEntry;
import com.dlp.platform.common.storage.DlqStore;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.EventSink;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.stream.config.StreamProperties;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * 原始事件消费者：at-least-once 持久化到事件存储（Req 14.1/14.5）。
 * 消费 raw-events-* → 持久化；失败则入死信队列按指数退避重试（Req 14.3/14.4）。
 * 与 flink-jobs 检测路径解耦：存储故障不影响检测（Req 18.6）。
 */
@Component
public class RawEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(RawEventConsumer.class);

    private final EventBus eventBus;
    private final EventSink eventSink;
    private final DlqStore dlqStore;
    private final StreamProperties props;

    public RawEventConsumer(EventBus eventBus, EventSink eventSink, DlqStore dlqStore, StreamProperties props) {
        this.eventBus = eventBus;
        this.eventSink = eventSink;
        this.dlqStore = dlqStore;
        this.props = props;
    }

    @PostConstruct
    public void subscribeToRawEvents() {
        for (com.dlp.platform.common.enums.Channel channel : com.dlp.platform.common.enums.Channel.values()) {
            eventBus.subscribe(Topics.rawEvents(channel.getCode()), this::onMessage);
        }
    }

    private void onMessage(EventBusMessage message) {
        if (message.payload() instanceof TelemetryEvent event) {
            consume(event, message.topic());
        }
    }

    /**
     * 持久化单条事件；失败入死信队列。
     */
    public void consume(TelemetryEvent event, String topic) {
        boolean ok = eventSink.persist(event);
        if (ok) {
            log.debug("事件落地成功 tenantId={} eventId={}", event.tenantId(), event.eventId());
            return;
        }
        // 首次重试在 initial 间隔后
        Instant next = Instant.now().plusMillis(props.dlqInitialIntervalMs());
        DlqEntry entry = new DlqEntry(
                UUID.randomUUID().toString(), topic, event.tenantId(), event,
                0, next, Instant.now(), "persist failed");
        dlqStore.enqueue(entry);
        log.warn("事件落地失败，入死信队列 tenantId={} eventId={}", event.tenantId(), event.eventId());
    }
}
