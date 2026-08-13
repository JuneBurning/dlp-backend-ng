package com.dlp.platform.common.storage.clickhouse;

import com.clickhouse.jdbc.ClickHouseDataSource;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

/**
 * ClickHouse 接入配置。仅当 {@code dlp.timeseries.provider=clickhouse} 时启用，
 * 覆盖 platform-common 默认的 InMemoryTimeSeriesStore。
 *
 * <p>注意：ClickHouse 有独立 DataSource（clickhouseDataSource），
 * 与业务 PostgreSQL 主 DataSource 隔离，不参与 JPA 事务。
 */
@Configuration
@EnableConfigurationProperties(ClickHouseProperties.class)
@ConditionalOnProperty(prefix = "dlp.timeseries", name = "provider", havingValue = "clickhouse")
public class ClickHouseConfiguration {

    private static final Logger log = LoggerFactory.getLogger(ClickHouseConfiguration.class);

    @Bean
    @ConditionalOnMissingBean(name = "clickHouseDataSource")
    public DataSource clickHouseDataSource(ClickHouseProperties props) {
        try {
            Properties info = new Properties();
            info.setProperty("user", props.getUsername());
            info.setProperty("password", props.getPassword() == null ? "" : props.getPassword());
            DataSource ds = new ClickHouseDataSource(props.getUrl(), info);
            if (props.isAutoInitSchema()) {
                initSchema(ds, props.getTable());
            }
            log.info("ClickHouse 数据源就绪 url={} table={}", props.getUrl(), props.getTable());
            return ds;
        } catch (SQLException e) {
            throw new ClickHouseStoreException("初始化 ClickHouse 数据源失败: " + props.getUrl(), e);
        }
    }

    @Bean
    @ConditionalOnMissingBean(TimeSeriesStore.class)
    public TimeSeriesStore clickHouseTimeSeriesStore(DataSource clickHouseDataSource,
                                                     ClickHouseProperties props, ObjectMapper objectMapper) {
        return new ClickHouseTimeSeriesStore(clickHouseDataSource, props.getTable(), objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean(ClickHouseTtlManager.class)
    public ClickHouseTtlManager clickHouseTtlManager(DataSource clickHouseDataSource, ClickHouseProperties props) {
        return new ClickHouseTtlManager(clickHouseDataSource, props);
    }

    private void initSchema(DataSource ds, String table) {
        String ddl = "CREATE TABLE IF NOT EXISTS " + table + " ("
                + "tenant_id String, series String, ts DateTime64(3), point String"
                + ") ENGINE = MergeTree() ORDER BY (tenant_id, series, ts)";
        try (Connection conn = ds.getConnection(); Statement st = conn.createStatement()) {
            st.execute(ddl);
            log.info("ClickHouse 表就绪 table={}", table);
        } catch (SQLException e) {
            throw new ClickHouseStoreException("创建 ClickHouse 表失败: " + table, e);
        }
    }
}
