package com.dlp.platform.retention.repository;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 租户保留配置实体（PostgreSQL；H2 PG 模式兼容）。
 * tenantId 为主键——register 按 tenantId 幂等 upsert。
 */
@Entity
@Table(name = "retention_configs")
public class RetentionConfigEntity {

    @Id
    private String tenantId;
    private Integer retentionDays;
    private Integer hotDays;
    private Integer warmDays;

    public RetentionConfigEntity() {
    }

    public RetentionConfigEntity(String tenantId, Integer retentionDays, Integer hotDays, Integer warmDays) {
        this.tenantId = tenantId;
        this.retentionDays = retentionDays;
        this.hotDays = hotDays;
        this.warmDays = warmDays;
    }

    public static RetentionConfigEntity of(RetentionConfigStore.RetentionConfig cfg) {
        return new RetentionConfigEntity(cfg.tenantId(), cfg.retentionDays(), cfg.hotDays(), cfg.warmDays());
    }

    public RetentionConfigStore.RetentionConfig toDomain() {
        return new RetentionConfigStore.RetentionConfig(tenantId, retentionDays, hotDays, warmDays);
    }

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    public Integer getRetentionDays() {
        return retentionDays;
    }

    public void setRetentionDays(Integer retentionDays) {
        this.retentionDays = retentionDays;
    }

    public Integer getHotDays() {
        return hotDays;
    }

    public void setHotDays(Integer hotDays) {
        this.hotDays = hotDays;
    }

    public Integer getWarmDays() {
        return warmDays;
    }

    public void setWarmDays(Integer warmDays) {
        this.warmDays = warmDays;
    }
}
