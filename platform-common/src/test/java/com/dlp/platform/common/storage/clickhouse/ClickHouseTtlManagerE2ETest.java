package com.dlp.platform.common.storage.clickhouse;

import com.clickhouse.jdbc.ClickHouseDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.Statement;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ClickHouseTtlManager} 对真实 ClickHouse 的端到端验证（design.md §6.5 降冷/TTL）。
 * 仅当 {@code RETENTION_E2E=true} 时运行（ClickHouse 镜像未缓存）。
 */
@Testcontainers(disabledWithoutDocker = true)
@EnabledIfEnvironmentVariable(named = "RETENTION_E2E", matches = "true")
class ClickHouseTtlManagerE2ETest {

    @Container
    static final GenericContainer<?> ch = new GenericContainer<>("clickhouse/clickhouse-server:22.8.10.24-alpine")
            .withExposedPorts(8123)
            .waitingFor(Wait.forHttp("/ping").forPort(8123)
                    .forStatusCode(200)
                    .withStartupTimeout(Duration.ofMinutes(3)));

    private ClickHouseTtlManager manager() throws Exception {
        String url = "jdbc:ch://" + ch.getHost() + ":" + ch.getMappedPort(8123) + "/default";
        ClickHouseDataSource ds = new ClickHouseDataSource(url);
        // 建表（镜像 ClickHouseConfiguration.initSchema）
        try (Connection conn = ds.getConnection(); Statement st = conn.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS dlp_ts_points ("
                    + "tenant_id String, series String, ts DateTime64(3), point String"
                    + ") ENGINE = MergeTree() ORDER BY (tenant_id, series, ts)");
        }
        ClickHouseProperties props = new ClickHouseProperties();
        props.setTable("dlp_ts_points");
        props.setTtlDays(0); // 构造时不自动应用
        return new ClickHouseTtlManager(ds, props);
    }

    @Test
    void applyTtlThenQueryBack() throws Exception {
        ClickHouseTtlManager mgr = manager();
        assertThat(mgr.applyTtl(30)).isTrue();
        String ttl = mgr.currentTtl();
        assertThat(ttl).contains("ts").contains("INTERVAL 30 DAY");
    }

    @Test
    void noTtlByDefaultReturnsNull() throws Exception {
        ClickHouseTtlManager mgr = manager();
        // 表刚建无 TTL 子句
        assertThat(mgr.currentTtl()).isNull();
    }
}
