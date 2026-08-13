package com.dlp.platform.common.storage.clickhouse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * ClickHouse 表级 TTL 管理器（design.md §6.5 降冷/TTL）。
 * 由 {@link ClickHouseConfiguration} 注册为 @Bean（仅 {@code dlp.timeseries.provider=clickhouse} 时）。
 * 按 {@code dlp.timeseries.clickhouse.ttl-days}（缺省 0=不设 TTL）对 {@code dlp_ts_points}
 * 应用 {@code ALTER TABLE ... MODIFY TTL ts + INTERVAL N DAY}——ClickHouse 在 merge 时自动删除超期行。
 *
 * <p><b>诚实说明</b>：ClickHouse TTL 是<strong>表级</strong>机制（非 per-tenant per-doc），
 * 与 {@link com.dlp.platform.common.storage.RetentionStore} 的 per-doc 模型不同。
 * 本管理器配置表级 TTL（全表统一保留期），per-tenant 清理仍由 {@code RetentionStore}（事件层 OpenSearch）承担。
 */
public class ClickHouseTtlManager {

    private static final Logger log = LoggerFactory.getLogger(ClickHouseTtlManager.class);

    private final DataSource dataSource;
    private final String table;
    private final int ttlDays;

    public ClickHouseTtlManager(DataSource clickHouseDataSource, ClickHouseProperties props) {
        this.dataSource = clickHouseDataSource;
        this.table = props.getTable();
        this.ttlDays = props.getTtlDays();
        if (ttlDays > 0) {
            applyTtl(ttlDays);
        }
    }

    /** 应用表级 TTL（N 天后自动删除）。返回是否实际执行了 ALTER。 */
    public boolean applyTtl(int days) {
        String ttl = "ts + INTERVAL " + Math.max(1, days) + " DAY";
        String ddl = "ALTER TABLE " + table + " MODIFY TTL " + ttl;
        try (Connection conn = dataSource.getConnection(); Statement st = conn.createStatement()) {
            st.execute(ddl);
            log.info("ClickHouse 表 TTL 已应用 table={} ttl={}", table, ttl);
            return true;
        } catch (SQLException e) {
            throw new ClickHouseStoreException("应用 ClickHouse TTL 失败: " + table, e);
        }
    }

    /** 查询当前表 TTL 表达式（解析 SHOW CREATE TABLE）。无 TTL 返回 null。 */
    public String currentTtl() {
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SHOW CREATE TABLE " + table)) {
            if (rs.next()) {
                String ddl = rs.getString(1);
                int idx = ddl.indexOf("TTL ");
                if (idx < 0) {
                    return null;
                }
                String rest = ddl.substring(idx + 4);
                int end = rest.indexOf(',');
                return end < 0 ? rest.trim() : rest.substring(0, end).trim();
            }
            return null;
        } catch (SQLException e) {
            throw new ClickHouseStoreException("查询 ClickHouse TTL 失败: " + table, e);
        }
    }

    public int configuredTtlDays() {
        return ttlDays;
    }
}
