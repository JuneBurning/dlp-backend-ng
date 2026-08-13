package com.dlp.platform.policy.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.enums.PolicyStatus;
import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.storage.kafka.KafkaEventBus;
import com.dlp.platform.policy.repository.PolicyStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 真实 Kafka 端到端验证：dlp.bus.provider=kafka 下，{@link PolicyService#publishPolicy(String)}
 * 经真实 Kafka 把策略变更发布到 policy-updates Topic。
 *
 * <p>confluentinc/cp-kafka:7.4.0 本机已缓存（启动快）。无 Docker 时 disabledWithoutDocker 优雅跳过。
 * 策略发布路径已有 H2+InMemoryEventBus 单测覆盖（{@code PolicyServiceTest}）；本测试验证真实 Kafka 链路。
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class PolicyPublishKafkaE2ETest {

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.4.0"));

    @DynamicPropertySource
    static void kafkaProps(DynamicPropertyRegistry registry) {
        registry.add("dlp.bus.provider", () -> "kafka");
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("spring.kafka.consumer.auto-offset-reset", () -> "earliest");
    }

    @Autowired
    private PolicyService policyService;

    @Autowired
    private PolicyStore store;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void publishPolicy_emitsToRealKafka() throws Exception {
        String tenant = "t-e2e";
        TenantContextHolder.set(new TenantContext(tenant, UUID.randomUUID().toString()));
        try {
            // 种子一条 DRAFT 策略
            store.save(new Policy("e2e-pol", tenant, Channel.EMAIL, "{\"keywords\":[\"x\"]}", 1, PolicyStatus.DRAFT));

            // 测试侧 Kafka 消费者订阅 policy-updates（独立消费组，earliest 不漏）
            Properties cfg = new Properties();
            cfg.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
            cfg.put(ConsumerConfig.GROUP_ID_CONFIG, "policy-e2e-test-" + System.nanoTime());
            cfg.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
            cfg.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
            cfg.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
            cfg.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class);
            try (KafkaConsumer<String, byte[]> consumer = new KafkaConsumer<>(cfg)) {
                consumer.subscribe(List.of(PolicyService.POLICY_UPDATES_TOPIC));
                // 先 poll 一次触发加入消费组
                consumer.poll(Duration.ofMillis(500));

                // 发布策略 → 经 KafkaEventBus 真实 Kafka produce
                policyService.publishPolicy("e2e-pol");

                // 轮询直到收到记录（最多 30s）
                byte[] value = null;
                long deadline = System.currentTimeMillis() + 30_000L;
                while (System.currentTimeMillis() < deadline && value == null) {
                    ConsumerRecords<String, byte[]> records = consumer.poll(Duration.ofMillis(500));
                    for (ConsumerRecord<String, byte[]> r : records) {
                        value = r.value();
                        break;
                    }
                }
                assertThat(value).as("Kafka 未在超时内收到 policy-updates 消息").isNotNull();

                // 反序列化信封 → 还原 Policy，断言为刚发布的策略
                KafkaEventBus.Envelope env = mapper.readValue(value, KafkaEventBus.Envelope.class);
                Object payload = mapper.treeToValue(env.payload(), Class.forName(env.type()));
                assertThat(payload).isInstanceOf(Policy.class);
                Policy published = (Policy) payload;
                assertThat(published.policyId()).isEqualTo("e2e-pol");
                assertThat(published.status()).isEqualTo(PolicyStatus.PUBLISHED);
                assertThat(env.tenantId()).isEqualTo(tenant);
            }
        } finally {
            TenantContextHolder.clear();
        }
    }
}
