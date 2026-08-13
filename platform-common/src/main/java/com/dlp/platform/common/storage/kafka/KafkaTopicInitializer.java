package com.dlp.platform.common.storage.kafka;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.storage.Topics;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Kafka 主题自动初始化器。
 *
 * <p>背景：平台其余真实中间件（OpenSearch/ClickHouse/MinIO/Milvus/Nebula）均在启动时自建
 * schema（{@code CREATE IF NOT EXISTS}），唯独 Kafka 主题此前依赖 broker 的
 * {@code auto.create.topics.enable=true}；生产 broker 通常关闭该开关，会导致发布/订阅在人工建好主题前失败。
 * 本类补齐这一缺口：在 {@code dlp.bus.provider=kafka} 且 {@code dlp.bus.kafka.auto-create-topics=true}
 * （缺省 true）时，于上下文刷新期幂等创建全部已知主题。
 *
 * <p>语义：
 * <ul>
 *   <li>静态主题：{@link Topics#POLICY_UPDATES} / {@link Topics#ALERT_EVENTS} /
 *       {@link Topics#PLAYBOOK_TRIGGERS} / {@link Topics#TRUST_EVENTS} / {@link Topics#EXTERNAL_EVENTS}。</li>
 *   <li>动态通道主题：{@code raw-events-{channel}}，按 {@link Channel} 枚举全量预建，
 *       未知通道仍可由 broker 自动创建（若开启）或运行时按需创建。</li>
 *   <li>创建失败一律降级：记录 warn 并返回，不阻断上下文启动（与其它中间件 init 失败降级一致）。</li>
 * </ul>
 *
 * <p>{@link InitializingBean#afterPropertiesSet()} 在 bean 装配完成后同步执行，早于
 * {@link KafkaEventBus} 的 {@code SmartLifecycle.start()}，故主题先于消费容器就绪。
 */
public class KafkaTopicInitializer implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(KafkaTopicInitializer.class);

    private final KafkaProperties kafkaProperties;
    private final boolean autoCreate;
    private final int partitions;
    private final int replicationFactor;
    private final Duration initTimeout;

    public KafkaTopicInitializer(KafkaProperties kafkaProperties,
                                 boolean autoCreate,
                                 int partitions,
                                 int replicationFactor,
                                 Duration initTimeout) {
        this.kafkaProperties = kafkaProperties;
        this.autoCreate = autoCreate;
        this.partitions = Math.max(1, partitions);
        this.replicationFactor = Math.max(1, replicationFactor);
        this.initTimeout = initTimeout;
    }

    @Override
    public void afterPropertiesSet() {
        if (!autoCreate) {
            log.info("Kafka 主题自动创建已关闭（dlp.bus.kafka.auto-create-topics=false），跳过初始化");
            return;
        }
        List<NewTopic> topics = buildTopics();
        Map<String, Object> adminConfigs = kafkaProperties.buildAdminProperties();
        AdminClient admin = AdminClient.create(adminConfigs);
        try {
            var result = admin.createTopics(topics);
            result.all().get(initTimeout.toMillis(), TimeUnit.MILLISECONDS);
            log.info("Kafka 主题初始化完成：{}（partitions={}, rf={})", topicNames(topics), partitions, replicationFactor);
        } catch (TimeoutException te) {
            log.warn("Kafka 主题初始化超时（{}），降级跳过；broker 不可达或响应慢。主题将按需创建/失败。", initTimeout);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            log.warn("Kafka 主题初始化被中断，降级跳过");
        } catch (Exception e) {
            // TopicExistsException、broker 不可达等一律降级，不阻断启动
            log.warn("Kafka 主题初始化失败，降级跳过（主题可能已存在或 broker 不可达）：{}", e.getMessage());
        } finally {
            // 显式短超时关闭，避免 broker 不可达时 close() 阻塞默认 ~10s
            admin.close(Duration.ofSeconds(2));
        }
    }

    List<NewTopic> buildTopics() {
        List<NewTopic> topics = new ArrayList<>();
        for (String name : staticTopicNames()) {
            topics.add(new NewTopic(name, partitions, (short) replicationFactor));
        }
        for (Channel ch : Channel.values()) {
            topics.add(new NewTopic(Topics.rawEvents(ch.getCode()), partitions, (short) replicationFactor));
        }
        return topics;
    }

    /** 静态主题名清单（供测试与复用）。 */
    static List<String> staticTopicNames() {
        return List.of(
                Topics.POLICY_UPDATES,
                Topics.ALERT_EVENTS,
                Topics.PLAYBOOK_TRIGGERS,
                Topics.TRUST_EVENTS,
                Topics.UEBA_BASELINES,
                Topics.UEBA_PEER_DEVIATIONS,
                Topics.UEBA_RISK_SCORES,
                Topics.EXTERNAL_EVENTS);
    }

    private static List<String> topicNames(List<NewTopic> topics) {
        List<String> names = new ArrayList<>();
        for (NewTopic t : topics) {
            names.add(t.name());
        }
        return names;
    }
}
