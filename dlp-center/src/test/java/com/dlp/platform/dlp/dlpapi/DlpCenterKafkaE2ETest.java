package com.dlp.platform.dlp.dlpapi;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.storage.Topics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 真实 Kafka 端到端验证（dlp.bus.provider=kafka）：启动 Kafka 容器，验证
 * {@code EventBus.publish(ALERT_EVENTS)} 经真实 Kafka → {@code TimeSeriesBuilder} 消费 →
 * {@code TimeSeriesStore} 写入 → 仪表盘分布读取的完整链路。
 *
 * <p>遵循仓库 testcontainers 约定：仅 {@code @Testcontainers(disabledWithoutDocker=true)} 门控——
 * Docker 可用时随常规套件运行（Kafka 镜像 confluentinc/cp-kafka:7.4.0 本机已缓存），无 Docker 时优雅跳过。
 * TimeSeriesStore 仍走 InMemory（其 ClickHouse 实现已单独覆盖；本测试聚焦真实 Kafka EventBus 集成）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class DlpCenterKafkaE2ETest {

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.4.0"));

    @DynamicPropertySource
    static void kafkaProps(DynamicPropertyRegistry registry) {
        registry.add("dlp.bus.provider", () -> "kafka");
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
        registry.add("spring.kafka.consumer.group-id", () -> "dlp-e2e-kafka");
        // earliest：消费者加入后从最早已读位点消费，保证不漏发布过的消息
        registry.add("spring.kafka.consumer.auto-offset-reset", () -> "earliest");
    }

    @Autowired
    private EventBus eventBus;

    @Autowired
    private TimeSeriesStore timeSeriesStore;

    @Autowired
    private org.springframework.test.web.servlet.MockMvc mvc;

    @Test
    void alertPublishedViaKafka_reachesTimeSeriesAndDashboard() throws Exception {
        // 用独立租户 t-e2e，避开 t-default 种子告警干扰（TimeSeriesStore 对该租户为空）
        String tenant = "t-e2e";
        Alert alert = new Alert("e2e-alert-1", tenant, "e2e-rule", AlertSeverity.CRITICAL,
                0.9, java.util.List.of("e2e-ev-1"), AlertStatus.NEW, "dlp");

        // 发布到 alert-events Topic（真实 Kafka produce）
        eventBus.publish(Topics.ALERT_EVENTS, tenant, tenant, alert);

        // 等待：Kafka 消费者 → TimeSeriesBuilder → TimeSeriesStore 写入（异步，最多 40s）
        long deadline = System.currentTimeMillis() + 40_000L;
        long count = 0;
        while (System.currentTimeMillis() < deadline) {
            count = timeSeriesStore.count(tenant, "alerts");
            if (count >= 1) break;
            Thread.sleep(500L);
        }
        org.hamcrest.MatcherAssert.assertThat("Kafka 消费者未在超时内写入 TimeSeriesStore",
                count, org.hamcrest.Matchers.greaterThanOrEqualTo(1L));

        // 仪表盘分布从 TimeSeriesStore 读取 → critical 计数 >= 1（来自真实 Kafka 链路）
        org.springframework.http.HttpHeaders h = new org.springframework.http.HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.add(ApiConstants.HEADER_TENANT_ID, tenant);
        mvc.perform(get("/api/dlp/dashboard/alert-distribution").headers(h))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data[0].category").value("critical"))
                .andExpect(jsonPath("$.data[0].count", org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }
}
