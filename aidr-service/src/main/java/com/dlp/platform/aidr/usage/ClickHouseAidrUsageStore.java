package com.dlp.platform.aidr.usage;

import com.dlp.platform.common.storage.clickhouse.ClickHouseProperties;
import com.dlp.platform.common.storage.clickhouse.ClickHouseStoreException;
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

/**
 * ClickHouse 版用量统计存储（design.md §3.10：用量统计走 ClickHouse OLAP）。
 * 激活：{@code dlp.aidr.usage-store=clickhouse}（需同时 {@code dlp.timeseries.provider=clickhouse}
 * 提供 {@code clickHouseDataSource} Bean）。表 {@code aidr_usage}
 * {@code (tenant_id String, app_id String, user String, blocked UInt8, high_risk UInt8, ts DateTime64(3))}。
 */
@Component
@ConditionalOnMissingBean(AidrUsageStore.class)
@ConditionalOnProperty(prefix = "dlp.aidr", name = "usage-store", havingValue = "clickhouse")
public class ClickHouseAidrUsageStore implements AidrUsageStore {

    private static final Logger log = LoggerFactory.getLogger(ClickHouseAidrUsageStore.class);

    private final DataSource dataSource;
    private final String table;

    public ClickHouseAidrUsageStore(DataSource clickHouseDataSource, ClickHouseProperties props) {
        this.dataSource = clickHouseDataSource;
        this.table = props.getAidrUsageTable();
        if (props.isAutoInitSchema()) {
            initSchema(this.table);
        }
        log.info("ClickHouse AIDR 用量统计存储就绪 table={}", this.table);
    }

    @Override
    public void record(UsageEvent event) {
        String sql = "INSERT INTO " + table + " (tenant_id, app_id, user, blocked, high_risk, ts) VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, event.tenantId());
            ps.setString(2, event.appId());
            ps.setString(3, event.user());
            ps.setByte(4, event.blocked() ? (byte) 1 : (byte) 0);
            ps.setByte(5, event.highRisk() ? (byte) 1 : (byte) 0);
            ps.setTimestamp(6, Timestamp.from(event.timestamp()));
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ClickHouseStoreException("写入 AIDR 用量事件失败 tenantId=" + event.tenantId(), e);
        }
    }

    @Override
    public UsageStats aggregate(String tenantId, Instant from, Instant to) {
        StringBuilder sql = new StringBuilder("SELECT count(), sum(blocked), sum(high_risk), uniqExact(user) FROM ")
                .append(table).append(" WHERE tenant_id = ?");
        if (from != null) {
            sql.append(" AND ts >= ?");
        }
        if (to != null) {
            sql.append(" AND ts <= ?");
        }
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            ps.setString(idx++, tenantId);
            if (from != null) {
                ps.setTimestamp(idx++, Timestamp.from(from));
            }
            if (to != null) {
                ps.setTimestamp(idx++, Timestamp.from(to));
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    long total = rs.getLong(1);
                    long blocked = rs.getLong(2);
                    long risk = rs.getLong(3);
                    long users = rs.getLong(4);
                    return new UsageStats(total, blocked, risk, users);
                }
                return new UsageStats(0, 0, 0, 0);
            }
        } catch (SQLException e) {
            throw new ClickHouseStoreException("聚合 AIDR 用量统计失败 tenantId=" + tenantId, e);
        }
    }

    private void initSchema(String table) {
        String ddl = "CREATE TABLE IF NOT EXISTS " + table + " ("
                + "tenant_id String, app_id String, user String, "
                + "blocked UInt8, high_risk UInt8, ts DateTime64(3)"
                + ") ENGINE = MergeTree() ORDER BY (tenant_id, ts)";
        try (Connection conn = dataSource.getConnection(); Statement st = conn.createStatement()) {
            st.execute(ddl);
            log.info("ClickHouse AIDR 用量表就绪 table={}", table);
        } catch (SQLException e) {
            throw new ClickHouseStoreException("创建 ClickHouse AIDR 用量表失败: " + table, e);
        }
    }
}
