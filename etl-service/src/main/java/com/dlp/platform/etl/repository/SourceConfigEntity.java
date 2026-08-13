package com.dlp.platform.etl.repository;

import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Map;

/**
 * 租户外部数据源配置实体（PostgreSQL；H2 PG 模式兼容）。
 * 主键 id = tenantId + "|" + sourceType（单 PK，仿 retention 风格）；register 按主键 upsert。
 * connectionParams 经 {@link ConnectionParamsConverter} 行式编码存为文本列。
 */
@Entity
@Table(name = "etl_source_configs")
public class SourceConfigEntity {

    @Id
    private String id;
    private String tenantId;
    private String sourceType;
    private boolean enabled;
    private Long pollIntervalMs;

    @Convert(converter = ConnectionParamsConverter.class)
    private Map<String, String> connectionParams;

    public SourceConfigEntity() {
    }

    public SourceConfigEntity(String id, String tenantId, String sourceType, boolean enabled,
                              Long pollIntervalMs, Map<String, String> connectionParams) {
        this.id = id;
        this.tenantId = tenantId;
        this.sourceType = sourceType;
        this.enabled = enabled;
        this.pollIntervalMs = pollIntervalMs;
        this.connectionParams = connectionParams;
    }

    public static SourceConfigEntity of(SourceConfigStore.SourceConfig cfg) {
        String id = cfg.tenantId() + "|" + cfg.sourceType();
        return new SourceConfigEntity(id, cfg.tenantId(), cfg.sourceType(), cfg.enabled(),
                cfg.pollIntervalMs(), cfg.connectionParams());
    }

    public SourceConfigStore.SourceConfig toDomain() {
        return new SourceConfigStore.SourceConfig(
                tenantId, sourceType, enabled, pollIntervalMs, connectionParams
        );
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Long getPollIntervalMs() { return pollIntervalMs; }
    public void setPollIntervalMs(Long pollIntervalMs) { this.pollIntervalMs = pollIntervalMs; }
    public Map<String, String> getConnectionParams() { return connectionParams; }
    public void setConnectionParams(Map<String, String> connectionParams) { this.connectionParams = connectionParams; }
}
