package com.dlp.platform.common.storage.kafka;

import com.dlp.platform.common.storage.EventBus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

import java.time.Duration;
import java.util.Map;

/**
 * Kafka 事件总线自动配置。激活条件：{@code dlp.bus.provider=kafka}（缺省回落 InMemoryEventBus）。
 * 与既有真实中间件实现风格一致（OpenSearch/ClickHouse 等：@ConditionalOnProperty + provided 依赖）。
 *
 * <p>ProducerFactory/ConsumerFactory 以 String(key) + byte[](value) 类型自建，不依赖 spring.kafka.*-serializer
 * 配置；bootstrap-servers 取自 Spring Boot 的 {@link KafkaProperties}（spring.kafka.bootstrap-servers）。
 * 信封 serde 在 {@link KafkaEventBus} 内完成，故 value 以原始 byte[] 透传。
 */
@Configuration
@ConditionalOnProperty(prefix = "dlp.bus", name = "provider", havingValue = "kafka")
public class KafkaEventBusConfiguration {

    @Bean
    public ProducerFactory<String, byte[]> kafkaBusProducerFactory(KafkaProperties kafkaProperties) {
        Map<String, Object> configs = kafkaProperties.buildProducerProperties(null);
        configs.put(org.apache.kafka.clients.producer.ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        configs.put(org.apache.kafka.clients.producer.ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        return new DefaultKafkaProducerFactory<>(configs);
    }

    @Bean
    public KafkaTemplate<String, byte[]> kafkaBusTemplate(ProducerFactory<String, byte[]> pf) {
        return new KafkaTemplate<>(pf);
    }

    @Bean
    public ConsumerFactory<String, byte[]> kafkaBusConsumerFactory(KafkaProperties kafkaProperties) {
        Map<String, Object> configs = kafkaProperties.buildConsumerProperties(null);
        configs.put(org.apache.kafka.clients.consumer.ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        configs.put(org.apache.kafka.clients.consumer.ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
        // 关闭自动提交，由容器管理 offset（at-least-once）
        configs.put(org.apache.kafka.clients.consumer.ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        return new DefaultKafkaConsumerFactory<>(configs);
    }

    @Bean(name = "dlpBusGroupId")
    public String dlpBusGroupId(KafkaProperties kafkaProperties) {
        String group = kafkaProperties.getConsumer().getGroupId();
        return group == null || group.isBlank() ? "dlp-center-bus" : group;
    }

    @Bean
    @org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean(EventBus.class)
    public EventBus eventBus(KafkaTemplate<String, byte[]> template,
                              ConsumerFactory<String, byte[]> consumerFactory,
                              ObjectMapper objectMapper,
                              @org.springframework.beans.factory.annotation.Qualifier("dlpBusGroupId") String groupId) {
        return new KafkaEventBus(template, consumerFactory, objectMapper, groupId);
    }

    /**
     * 主题自动初始化器。在 {@code dlp.bus.kafka.auto-create-topics=true}（缺省）时幂等预建全部已知主题，
     * 使 Kafka 与其它中间件（OpenSearch/ClickHouse/MinIO/Milvus/Nebula）一致地在启动期自建 schema。
     * 失败降级、不阻断启动。
     */
    @Bean
    public KafkaTopicInitializer kafkaTopicInitializer(KafkaProperties kafkaProperties,
                                                        @Value("${dlp.bus.kafka.auto-create-topics:true}") boolean autoCreate,
                                                        @Value("${dlp.bus.kafka.topic-partitions:1}") int partitions,
                                                        @Value("${dlp.bus.kafka.topic-replication-factor:1}") int replicationFactor,
                                                        @Value("${dlp.bus.kafka.init-timeout-seconds:10}") long initTimeoutSeconds) {
        return new KafkaTopicInitializer(kafkaProperties, autoCreate, partitions, replicationFactor, Duration.ofSeconds(initTimeoutSeconds));
    }
}
