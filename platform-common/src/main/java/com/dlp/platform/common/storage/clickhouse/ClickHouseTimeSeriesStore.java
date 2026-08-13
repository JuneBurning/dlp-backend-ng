package com.dlp.platform.common.storage.clickhouse;

import com.dlp.platform.common.storage.DimensionTrendBucket;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.storage.TrendBucket;
import com.dlp.platform.common.storage.TenantIdValidator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ClickHouse 实现的时序存储（替代 InMemoryTimeSeriesStore，对应 design.md：ClickHouse 负责时序聚合/OLAP）。
 *
 * <p>表结构：{@code (tenant_id String, series String, ts DateTime64(3), point String)}，
 * 引擎 MergeTree，按 (tenant_id, series, ts) 排序。point 存 JSON，用 JSONExtractString 支持维度聚合。
 * 所有查询强制带 {@code tenant_id = ?} 过滤（Req 13.1 租户隔离）。
 */
public class ClickHouseTimeSeriesStore implements TimeSeriesStore {

    private static final Logger log = LoggerFactory.getLogger(ClickHouseTimeSeriesStore.class);

    private final DataSource dataSource;
    private final String table;
    private final ObjectMapper objectMapper;

    public ClickHouseTimeSeriesStore(DataSource dataSource, String table, ObjectMapper objectMapper) {
        this.dataSource = dataSource;
        this.table = table;
        this.objectMapper = objectMapper;
    }

    @Override
    public void write(String tenantId, String series, Map<String, Object> point, Instant timestamp) {
        TenantIdValidator.requireNonBlank(tenantId);
        String json = toJson(point);
        Instant ts = timestamp == null ? Instant.now() : timestamp;
        String sql = "INSERT INTO " + table + " (tenant_id, series, ts, point) VALUES (?, ?, ?, ?)";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tenantId);
            ps.setString(2, series);
            ps.setTimestamp(3, Timestamp.from(ts));
            ps.setString(4, json);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new ClickHouseStoreException("写入时序点失败 series=" + series, e);
        }
    }

    @Override
    public long count(String tenantId, String series) {
        String sql = "SELECT count() FROM " + table + " WHERE tenant_id = ? AND series = ?";
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, tenantId);
            ps.setString(2, series);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (SQLException e) {
            throw new ClickHouseStoreException("统计时序点失败 series=" + series, e);
        }
    }

    @Override
    public List<TrendBucket> trend(String tenantId, String series, Instant from, Instant to,
                                   TrendBucket.Granularity bucket) {
        String bucketFn = bucket == TrendBucket.Granularity.DAY ? "toStartOfDay(ts)" : "toStartOfHour(ts)";
        StringBuilder sql = new StringBuilder("SELECT ").append(bucketFn)
                .append(" AS b, count() AS c FROM ").append(table)
                .append(" WHERE tenant_id = ? AND series = ?");
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        params.add(series);
        if (from != null) {
            sql.append(" AND ts >= ?");
            params.add(Timestamp.from(from));
        }
        if (to != null) {
            sql.append(" AND ts < ?");
            params.add(Timestamp.from(to));
        }
        sql.append(" GROUP BY b ORDER BY b ASC");
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<TrendBucket> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(new TrendBucket(rs.getTimestamp(1).toInstant(), rs.getLong(2)));
                }
                return out;
            }
        } catch (SQLException e) {
            throw new ClickHouseStoreException("趋势聚合失败 series=" + series, e);
        }
    }

    @Override
    public Map<String, Long> countByDimension(String tenantId, String series, String dimension,
                                               Instant from, Instant to) {
        // 维度值从 JSON point 中提取：JSONExtractString(point, <dimension>)
        StringBuilder sql = new StringBuilder("SELECT JSONExtractString(point, ?) AS d, count() AS c FROM ")
                .append(table).append(" WHERE tenant_id = ? AND series = ?");
        List<Object> params = new ArrayList<>();
        params.add(dimension);
        params.add(tenantId);
        params.add(series);
        if (from != null) {
            sql.append(" AND ts >= ?");
            params.add(Timestamp.from(from));
        }
        if (to != null) {
            sql.append(" AND ts < ?");
            params.add(Timestamp.from(to));
        }
        sql.append(" GROUP BY d ORDER BY c DESC");
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                Map<String, Long> out = new LinkedHashMap<>();
                while (rs.next()) {
                    String key = rs.getString(1);
                    if (key != null && !key.isEmpty()) {
                        out.put(key, rs.getLong(2));
                    }
                }
                return out;
            }
        } catch (SQLException e) {
            throw new ClickHouseStoreException("维度聚合失败 series=" + series + " dim=" + dimension, e);
        }
    }

    private void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object p = params.get(i);
            if (p instanceof Timestamp t) {
                ps.setTimestamp(i + 1, t);
            } else {
                ps.setString(i + 1, p == null ? null : p.toString());
            }
        }
    }

    @Override
    public List<DimensionTrendBucket> trendByDimension(String tenantId, String series, String dimension,
                                                       Instant from, Instant to, TrendBucket.Granularity bucket) {
        TenantIdValidator.requireNonBlank(tenantId);
        String bucketFn = bucket == TrendBucket.Granularity.DAY ? "toStartOfDay(ts)" : "toStartOfHour(ts)";
        StringBuilder sql = new StringBuilder("SELECT ").append(bucketFn).append(" AS b, JSONExtractString(point, ?) AS d, count() AS c FROM ")
                .append(table).append(" WHERE tenant_id = ? AND series = ?");
        List<Object> params = new ArrayList<>();
        params.add(dimension);
        params.add(tenantId);
        params.add(series);
        if (from != null) {
            sql.append(" AND ts >= ?");
            params.add(Timestamp.from(from));
        }
        if (to != null) {
            sql.append(" AND ts < ?");
            params.add(Timestamp.from(to));
        }
        sql.append(" GROUP BY b, d ORDER BY b ASC");
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<DimensionTrendBucket> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(new DimensionTrendBucket(rs.getTimestamp(1).toInstant(),
                            rs.getString(2), rs.getLong(3)));
                }
                return out;
            }
        } catch (SQLException e) {
            throw new ClickHouseStoreException("维度趋势聚合失败 series=" + series + " dim=" + dimension, e);
        }
    }

    private String toJson(Map<String, Object> point) {
        try {
            return objectMapper.writeValueAsString(point == null ? Map.of() : point);
        } catch (Exception e) {
            return "{}";
        }
    }
}
