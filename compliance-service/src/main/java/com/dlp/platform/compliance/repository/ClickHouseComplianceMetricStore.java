package com.dlp.platform.compliance.repository;

import com.dlp.platform.common.storage.clickhouse.ClickHouseProperties;
import com.dlp.platform.common.storage.clickhouse.ClickHouseStoreException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ClickHouse 版合规指标存储（design.md §3.11：合规依赖 ClickHouse OLAP 聚合）。
 * 激活：{@code dlp.compliance.metric-store=clickhouse}（需同时 {@code dlp.timeseries.provider=clickhouse}
 * 提供 {@code clickHouseDataSource} Bean）。指标以 JSON 行追加落地，aggregate 取最新行。
 * 表结构：{@code (tenant_id String, metrics String, ts DateTime64(3))}，引擎 MergeTree。
 */
@Component
@ConditionalOnMissingBean(ComplianceMetricStore.class)
@ConditionalOnProperty(prefix = "dlp.compliance", name = "metric-store", havingValue = "clickhouse")
public class ClickHouseComplianceMetricStore implements ComplianceMetricStore {

    private static final Logger log = LoggerFactory.getLogger(ClickHouseComplianceMetricStore.class);
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final DataSource dataSource;
    private final String table;
    private final ObjectMapper mapper;

    public ClickHouseComplianceMetricStore(DataSource clickHouseDataSource,
                                           ClickHouseProperties props, ObjectMapper mapper) {
        this.dataSource = clickHouseDataSource;
        this.table = props.getComplianceTable();
        this.mapper = mapper;
        if (props.isAutoInitSchema()) {
            initSchema(this.table);
        }
        log.info("ClickHouse 合规指标存储就绪 table={}", this.table);
    }

    @Override
    public void putMetrics(String tenantId, Map<String, Object> metrics) {
        String json = toJson(metrics);
        String sql = "INSERT INTO " + table + " (tenant_id, metrics, ts) VALUES (?, ?, ?)";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tenantId);
            ps.setString(2, json);
            ps.setTimestamp(3, Timestamp.from(Instant.now()));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ClickHouseStoreException("写入合规指标失败 tenantId=" + tenantId, e);
        }
    }

    @Override
    public Map<String, Object> aggregate(String tenantId) {
        String sql = "SELECT metrics FROM " + table + " WHERE tenant_id = ? ORDER BY ts DESC LIMIT 1";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tenantId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String json = rs.getString(1);
                    if (json == null || json.isBlank()) {
                        return Map.of();
                    }
                    return mapper.readValue(json, MAP_TYPE);
                }
                return Map.of();
            }
        } catch (Exception e) {
            throw new ClickHouseStoreException("聚合合规指标失败 tenantId=" + tenantId, e);
        }
    }

    private void initSchema(String table) {
        String ddl = "CREATE TABLE IF NOT EXISTS " + table + " ("
                + "tenant_id String, metrics String, ts DateTime64(3)"
                + ") ENGINE = MergeTree() ORDER BY (tenant_id, ts)";
        try (Connection conn = dataSource.getConnection(); Statement st = conn.createStatement()) {
            st.execute(ddl);
            log.info("ClickHouse 合规指标表就绪 table={}", table);
        } catch (SQLException e) {
            throw new ClickHouseStoreException("创建 ClickHouse 合规指标表失败: " + table, e);
        }
    }

    private String toJson(Map<String, Object> metrics) {
        try {
            return mapper.writeValueAsString(metrics);
        } catch (Exception e) {
            throw new ClickHouseStoreException("序列化合规指标失败", e);
        }
    }
}
