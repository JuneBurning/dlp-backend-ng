package com.dlp.platform.platformmgmt.auth.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 租户 JPA 实体（表 platform_tenants，扁平存储 parent_id）。 */
@Entity
@Table(name = "platform_tenants")
public class TenantEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "parent_id", length = 64)
    private String parentId;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "isolation_mode", nullable = false, length = 32)
    private String isolationMode;

    @Column(name = "plan", nullable = false, length = 64)
    private String plan;

    @Column(name = "admin_contact", length = 128)
    private String adminContact;

    @Column(name = "data_retention_days", nullable = false)
    private int dataRetentionDays;

    @Column(name = "hot_tier_days", nullable = false)
    private int hotTierDays;

    @Column(name = "warm_tier_days", nullable = false)
    private int warmTierDays;

    @Column(name = "org_unit_count", nullable = false)
    private int orgUnitCount;

    @Column(name = "admin_seat_count", nullable = false)
    private int adminSeatCount;

    @Column(name = "protected_entity_count", nullable = false)
    private int protectedEntityCount;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    public TenantEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getParentId() { return parentId; }
    public void setParentId(String parentId) { this.parentId = parentId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getIsolationMode() { return isolationMode; }
    public void setIsolationMode(String isolationMode) { this.isolationMode = isolationMode; }
    public String getPlan() { return plan; }
    public void setPlan(String plan) { this.plan = plan; }
    public String getAdminContact() { return adminContact; }
    public void setAdminContact(String adminContact) { this.adminContact = adminContact; }
    public int getDataRetentionDays() { return dataRetentionDays; }
    public void setDataRetentionDays(int dataRetentionDays) { this.dataRetentionDays = dataRetentionDays; }
    public int getHotTierDays() { return hotTierDays; }
    public void setHotTierDays(int hotTierDays) { this.hotTierDays = hotTierDays; }
    public int getWarmTierDays() { return warmTierDays; }
    public void setWarmTierDays(int warmTierDays) { this.warmTierDays = warmTierDays; }
    public int getOrgUnitCount() { return orgUnitCount; }
    public void setOrgUnitCount(int orgUnitCount) { this.orgUnitCount = orgUnitCount; }
    public int getAdminSeatCount() { return adminSeatCount; }
    public void setAdminSeatCount(int adminSeatCount) { this.adminSeatCount = adminSeatCount; }
    public int getProtectedEntityCount() { return protectedEntityCount; }
    public void setProtectedEntityCount(int protectedEntityCount) { this.protectedEntityCount = protectedEntityCount; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
