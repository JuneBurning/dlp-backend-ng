package com.dlp.platform.common.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * 内存版事件总线。默认兜底实现（无 Kafka 环境与测试用）。
 * 保留各 Topic 的消息以支持重放（at-least-once 消费可回放历史）；订阅者同步回调以保证可测试确定性。
 * 由 PlatformCommonAutoConfiguration 作为 @Bean 注册（带 @ConditionalOnMissingBean，允许真实 Kafka 实现覆盖）。
 */
public class InMemoryEventBus implements EventBus {

    private static final Logger log = LoggerFactory.getLogger(InMemoryEventBus.class);

    private final Map<String, List<EventBusMessage>> messagesByTopic = new ConcurrentHashMap<>();
    private final Map<String, List<Consumer<EventBusMessage>>> listenersByTopic = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> offsets = new ConcurrentHashMap<>();

    @Override
    public synchronized void publish(String topic, String tenantId, String key, Object payload) {
        TenantIdValidator.requireNonBlank(tenantId);
        long offset = offsets.computeIfAbsent(topic, t -> new AtomicLong()).incrementAndGet();
        EventBusMessage message = new EventBusMessage(topic, tenantId, key, payload, Instant.now(), offset);
        messagesByTopic.computeIfAbsent(topic, t -> new CopyOnWriteArrayList<>()).add(message);
        log.debug("事件总线发布 topic={}, tenantId={}, key={}, offset={}", topic, tenantId, key, offset);
        List<Consumer<EventBusMessage>> listeners = listenersByTopic.get(topic);
        if (listeners != null) {
            for (Consumer<EventBusMessage> listener : listeners) {
                try {
                    listener.accept(message);
                } catch (Exception e) {
                    log.error("事件总线订阅者处理失败 topic={}", topic, e);
                }
            }
        }
    }

    @Override
    public void subscribe(String topic, Consumer<EventBusMessage> listener) {
        listenersByTopic.computeIfAbsent(topic, t -> new CopyOnWriteArrayList<>()).add(listener);
    }

    /** 回放某 Topic 全部历史消息给指定监听器（支持 at-least-once 消费恢复）。 */
    public synchronized void replay(String topic, Consumer<EventBusMessage> listener) {
        List<EventBusMessage> history = messagesByTopic.getOrDefault(topic, List.of());
        for (EventBusMessage m : history) {
            listener.accept(m);
        }
    }

    public List<EventBusMessage> history(String topic) {
        return List.copyOf(messagesByTopic.getOrDefault(topic, List.of()));
    }

    public long messageCount(String topic) {
        return messagesByTopic.getOrDefault(topic, List.of()).size();
    }

    public void clear() {
        messagesByTopic.clear();
        listenersByTopic.clear();
        offsets.clear();
    }
}
