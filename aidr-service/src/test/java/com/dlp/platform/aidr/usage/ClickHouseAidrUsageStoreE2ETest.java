package com.dlp.platform.aidr.usage;

import com.clickhouse.jdbc.ClickHouseDataSource;
import com.dlp.platform.common.storage.clickhouse.ClickHouseProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ClickHouseAidrUsageStore} 对真实 ClickHouse 的端到端验证（design.md §3.10 用量统计）。
 * 仅当 {@code AIDR_E2E=true} 时运行（ClickHouse 镜像未缓存，避免常规套件拉取阻塞）。
 * 用 GenericContainer 承载 clickhouse 镜像（testcontainers-bom 未管理 clickhouse 模块）。
 */
@Testcontainers(disabledWithoutDocker = true)
@EnabledIfEnvironmentVariable(named = "AIDR_E2E", matches = "true")
class ClickHouseAidrUsageStoreE2ETest {

    @Container
    static final GenericContainer<?> ch = new GenericContainer<>("clickhouse/clickhouse-server:22.8.10.24-alpine")
            .withExposedPorts(8123)
            .waitingFor(Wait.forHttp("/ping").forPort(8123)
                    .forStatusCode(200)
                    .withStartupTimeout(Duration.ofMinutes(3)));

    private ClickHouseAidrUsageStore store() throws Exception {
        String url = "jdbc:ch://" + ch.getHost() + ":" + ch.getMappedPort(8123) + "/default";
        ClickHouseDataSource ds = new ClickHouseDataSource(url);
        ClickHouseProperties props = new ClickHouseProperties();
        props.setAutoInitSchema(true);
        return new ClickHouseAidrUsageStore(ds, props);
    }

    @Test
    void recordAndAggregateRoundTripsThroughRealClickHouse() throws Exception {
        ClickHouseAidrUsageStore store = store();
        Instant now = Instant.now();
        store.record(new UsageEvent("t1", "app1", "u1", false, false, now));
        store.record(new UsageEvent("t1", "app1", "u2", true, false, now));
        store.record(new UsageEvent("t1", "app1", "u1", false, true, now));
        store.record(new UsageEvent("t2", "app1", "x", false, false, now)); // 其他租户

        UsageStats s = store.aggregate("t1", now.minus(1, ChronoUnit.MINUTES), now.plus(1, ChronoUnit.MINUTES));
        assertThat(s.total()).isEqualTo(3);
        assertThat(s.blocked()).isEqualTo(1);
        assertThat(s.highRisk()).isEqualTo(1);
        assertThat(s.distinctUsers()).isEqualTo(2); // u1, u2
    }

    @Test
    void aggregateUnknownTenantReturnsZeros() throws Exception {
        ClickHouseAidrUsageStore store = store();
        UsageStats s = store.aggregate("no-such-tenant", null, null);
        assertThat(s.total()).isZero();
        assertThat(s.distinctUsers()).isZero();
    }
}
