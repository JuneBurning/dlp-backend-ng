package com.dlp.platform.compliance.repository;

import com.clickhouse.jdbc.ClickHouseDataSource;
import com.dlp.platform.common.storage.clickhouse.ClickHouseProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ClickHouseComplianceMetricStore} 对真实 ClickHouse 的端到端验证（design.md §3.11：合规依赖 ClickHouse OLAP 聚合）。
 * 仅当 {@code COMPLIANCE_E2E=true} 时运行（ClickHouse 镜像未缓存，避免常规套件拉取阻塞）。
 * 用 GenericContainer 承载 clickhouse 镜像（避免 testcontainers-bom 未管理 clickhouse 模块的版本问题）。
 */
@Testcontainers(disabledWithoutDocker = true)
@EnabledIfEnvironmentVariable(named = "COMPLIANCE_E2E", matches = "true")
class ClickHouseComplianceMetricStoreE2ETest {

    @Container
    static final GenericContainer<?> ch = new GenericContainer<>("clickhouse/clickhouse-server:22.8.10.24-alpine")
            .withExposedPorts(8123)
            .waitingFor(Wait.forHttp("/ping").forPort(8123)
                    .forStatusCode(200)
                    .withStartupTimeout(Duration.ofMinutes(3)));

    private ClickHouseComplianceMetricStore store() throws Exception {
        String url = "jdbc:ch://" + ch.getHost() + ":" + ch.getMappedPort(8123) + "/default";
        DataSource ds = new ClickHouseDataSource(url);
        ClickHouseProperties props = new ClickHouseProperties();
        props.setAutoInitSchema(true);
        return new ClickHouseComplianceMetricStore(ds, props, new ObjectMapper());
    }

    @Test
    void putThenAggregateReturnsLatestMetrics() throws Exception {
        ClickHouseComplianceMetricStore store = store();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("compliantRate", 0.95);
        m.put("violations", 12);
        store.putMetrics("t1", m);

        Map<String, Object> got = store.aggregate("t1");
        assertThat(got).containsEntry("compliantRate", 0.95).containsEntry("violations", 12);
    }

    @Test
    void aggregateUnknownTenantReturnsEmpty() throws Exception {
        ClickHouseComplianceMetricStore store = store();
        assertThat(store.aggregate("no-such-tenant")).isEmpty();
    }

    @Test
    void aggregateReturnsLatestAfterMultiplePuts() throws Exception {
        ClickHouseComplianceMetricStore store = store();
        store.putMetrics("t2", Map.of("compliantRate", 0.80));
        store.putMetrics("t2", Map.of("compliantRate", 0.99));
        assertThat(store.aggregate("t2")).containsEntry("compliantRate", 0.99);
    }
}
