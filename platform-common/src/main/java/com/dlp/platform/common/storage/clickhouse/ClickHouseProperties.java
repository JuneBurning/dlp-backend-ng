package com.dlp.platform.common.storage.clickhouse;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ClickHouse 连接配置。通过 dlp.timeseries.clickhouse.* 配置；
 * dlp.timeseries.provider=clickhouse 时启用 {@link ClickHouseTimeSeriesStore}。
 */
@ConfigurationProperties(prefix = "dlp.timeseries.clickhouse")
public class ClickHouseProperties {

    /** JDBC URL，如 jdbc:ch://127.0.0.1:8123/default。 */
    private String url = "jdbc:ch://127.0.0.1:8123/default";

    /** 用户名。 */
    private String username = "default";

    /** 密码。 */
    private String password = "";

    /** 时序表名。 */
    private String table = "dlp_ts_points";

    /** 合规指标表名（compliance-service 的 ComplianceMetricStore 真实实现使用）。 */
    private String complianceTable = "compliance_metrics";

    /** AIDR 用量统计表名（aidr-service 的 AidrUsageStore 真实实现使用）。 */
    private String aidrUsageTable = "aidr_usage";

    /** 是否在启动时自动建表。 */
    private boolean autoInitSchema = true;

    /** 时序表 TTL 天数（>0 时启动应用表级 TTL，自动删除超期行；0=不设）。 */
    private int ttlDays = 0;

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getTable() {
        return table;
    }

    public void setTable(String table) {
        this.table = table;
    }

    public String getComplianceTable() {
        return complianceTable;
    }

    public void setComplianceTable(String complianceTable) {
        this.complianceTable = complianceTable;
    }

    public String getAidrUsageTable() {
        return aidrUsageTable;
    }

    public void setAidrUsageTable(String aidrUsageTable) {
        this.aidrUsageTable = aidrUsageTable;
    }

    public boolean isAutoInitSchema() {
        return autoInitSchema;
    }

    public void setAutoInitSchema(boolean autoInitSchema) {
        this.autoInitSchema = autoInitSchema;
    }

    public int getTtlDays() {
        return ttlDays;
    }

    public void setTtlDays(int ttlDays) {
        this.ttlDays = ttlDays;
    }
}
