package com.dlp.platform.common.storage.kafka;

import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.TenantIdValidator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.MessageListener;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Kafka 版事件总线（替代 InMemoryEventBus，对应 design.md：Kafka 为中央事件总线）。
 * 由 {@link KafkaEventBusConfiguration} 在 {@code dlp.bus.provider=kafka} 时注册。
 *
 * <p>设计要点：
 * <ul>
 *   <li>publish：将 payload 封装为 {@link Envelope}（含 tenantId/类型/JSON 树/时间戳），
 *       以 byte[] 发往 Kafka，key=tenantId（分区键，Req 13.4）。</li>
 *   <li>subscribe：登记回调；按 Topic 懒启动 {@link ConcurrentMessageListenerContainer}，
 *       收到记录后反序列化回具体类型并回调（保留 {@code instanceof Alert} 等模式匹配语义）。</li>
 *   <li>{@link SmartLifecycle}：上下文刷新后统一启动各 Topic 容器（@PostConstruct 期 subscribe 只登记，
 *       避免在 bean 未就绪时连 Broker）。</li>
 * </ul>
 * InMemory 版仍为默认兜底（无 Kafka 环境与测试用）。
 */
public class KafkaEventBus implements EventBus, SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(KafkaEventBus.class);

    /** 消息信封：承载 tenantId、payload 运行时类型、JSON 树、发布时间。 */
    public record Envelope(String tenantId, String type, JsonNode payload, String publishedAt) {
    }

    private final KafkaTemplate<String, byte[]> template;
    private final ConsumerFactory<String, byte[]> consumerFactory;
    private final ObjectMapper mapper;
    private final String groupId;

    private final Map<String, List<Consumer<EventBusMessage>>> listeners = new ConcurrentHashMap<>();
    private final Map<String, ConcurrentMessageListenerContainer<String, byte[]>> containers = new ConcurrentHashMap<>();
    private volatile boolean running = false;

    public KafkaEventBus(KafkaTemplate<String, byte[]> template, ConsumerFactory<String, byte[]> consumerFactory,
                          ObjectMapper mapper, String groupId) {
        this.template = template;
        this.consumerFactory = consumerFactory;
        this.mapper = mapper;
        this.groupId = groupId;
    }

    @Override
    public void publish(String topic, String tenantId, String key, Object payload) {
        TenantIdValidator.requireNonBlank(tenantId);
        try {
            Envelope env = new Envelope(tenantId, payload.getClass().getName(),
                    mapper.valueToTree(payload), Instant.now().toString());
            byte[] bytes = mapper.writeValueAsBytes(env);
            String partitionKey = key == null ? tenantId : key;
            template.send(topic, partitionKey, bytes);
            log.debug("Kafka 事件总线发布 topic={} tenantId={} key={}", topic, tenantId, partitionKey);
        } catch (Exception e) {
            throw new KafkaBusException("事件总线发布失败 topic=" + topic, e);
        }
    }

    @Override
    public void subscribe(String topic, Consumer<EventBusMessage> listener) {
        listeners.computeIfAbsent(topic, t -> new CopyOnWriteArrayList<>()).add(listener);
        if (running) {
            startContainer(topic);
        }
    }

    // ---- SmartLifecycle ----

    @Override
    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        for (String topic : listeners.keySet()) {
            startContainer(topic);
        }
        log.info("Kafka 事件总线已启动，订阅 Topic 数={}", listeners.size());
    }

    @Override
    public synchronized void stop() {
        running = false;
        for (ConcurrentMessageListenerContainer<String, byte[]> c : containers.values()) {
            try {
                c.stop();
            } catch (Exception e) {
                log.warn("停止 Kafka 消费容器失败: {}", e.getMessage());
            }
        }
        containers.clear();
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    // ---- 消费 ----

    /** 容器收到记录时调用：反序列化信封 → 还原 payload 具体类型 → 派发回调。 */
    void onRecord(ConsumerRecord<String, byte[]> record) {
        try {
            Envelope env = mapper.readValue(record.value(), Envelope.class);
            Object payload = mapper.treeToValue(env.payload(), Class.forName(env.type()));
            String tenantId = env.tenantId() == null ? record.key() : env.tenantId();
            Instant publishedAt = env.publishedAt() == null ? Instant.now() : Instant.parse(env.publishedAt());
            EventBusMessage message = new EventBusMessage(record.topic(), tenantId, record.key(),
                    payload, publishedAt, record.offset());
            List<Consumer<EventBusMessage>> ls = listeners.get(record.topic());
            if (ls != null) {
                for (Consumer<EventBusMessage> l : ls) {
                    try {
                        l.accept(message);
                    } catch (Exception e) {
                        log.error("Kafka 事件总线订阅者处理失败 topic={}", record.topic(), e);
                    }
                }
            }
        } catch (Exception e) {
            log.error("Kafka 事件总线反序列化/派发失败 topic={} offset={}", record.topic(), record.offset(), e);
        }
    }

    private synchronized void startContainer(String topic) {
        if (containers.containsKey(topic)) {
            return;
        }
        try {
            ContainerProperties props = new ContainerProperties(topic);
            props.setGroupId(groupId);
            props.setMessageListener((MessageListener<String, byte[]>) this::onRecord);
            ConcurrentMessageListenerContainer<String, byte[]> container =
                    new ConcurrentMessageListenerContainer<>(consumerFactory, props);
            container.setBeanName("bus-kafka-" + topic);
            container.start();
            containers.put(topic, container);
            log.info("Kafka 事件总线已订阅 Topic={} group={}", topic, groupId);
        } catch (Exception e) {
            log.warn("Kafka 事件总线订阅 Topic={} 失败（Broker 不可用？）: {}", topic, e.getMessage());
        }
    }
}
