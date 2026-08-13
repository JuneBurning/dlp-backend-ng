package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 告警分组（表 dlp_alert_groups）。entities 存 JSON TEXT。 */
@Entity
@Table(name = "dlp_alert_groups")
public class AlertGroupEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "title", nullable = false, length = 512)
    private String title;

    @Column(name = "severity", length = 16)
    private String severity;

    @Column(name = "rule_name", length = 128)
    private String ruleName;

    @Column(name = "aggregation_key", nullable = false, length = 128)
    private String aggregationKey;

    @Column(name = "member_count", nullable = false)
    private Integer memberCount;

    @Column(name = "first_time")
    private Instant firstTime;

    @Column(name = "last_time")
    private Instant lastTime;

    @Column(name = "entities", columnDefinition = "TEXT")
    private String entities;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public AlertGroupEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }
    public String getAggregationKey() { return aggregationKey; }
    public void setAggregationKey(String aggregationKey) { this.aggregationKey = aggregationKey; }
    public Integer getMemberCount() { return memberCount; }
    public void setMemberCount(Integer memberCount) { this.memberCount = memberCount; }
    public Instant getFirstTime() { return firstTime; }
    public void setFirstTime(Instant firstTime) { this.firstTime = firstTime; }
    public Instant getLastTime() { return lastTime; }
    public void setLastTime(Instant lastTime) { this.lastTime = lastTime; }
    public String getEntities() { return entities; }
    public void setEntities(String entities) { this.entities = entities; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
