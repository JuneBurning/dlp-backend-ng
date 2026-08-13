package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 行为规则 JPA 实体（表 dlp_behavior_rules）。规则主体存 rule_json TEXT，标量列冗余用于过滤/统计。 */
@Entity
@Table(name = "dlp_behavior_rules")
public class BehaviorRuleEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @Column(name = "channel", length = 32)
    private String channel;

    @Column(name = "severity", length = 16)
    private String severity;

    @Column(name = "action", length = 16)
    private String action;

    @Column(name = "mode", length = 16)
    private String mode;

    @Column(name = "priority", length = 8)
    private String priority;

    @Column(name = "enabled", nullable = false)
    private Boolean enabled;

    @Column(name = "publish_status", nullable = false, length = 16)
    private String publishStatus;

    @Column(name = "hit_count", nullable = false)
    private Integer hitCount;

    @Column(name = "rule_json", columnDefinition = "TEXT")
    private String ruleJson;

    @Column(name = "last_published_at")
    private Instant lastPublishedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public BehaviorRuleEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
    public String getPublishStatus() { return publishStatus; }
    public void setPublishStatus(String publishStatus) { this.publishStatus = publishStatus; }
    public Integer getHitCount() { return hitCount; }
    public void setHitCount(Integer hitCount) { this.hitCount = hitCount; }
    public String getRuleJson() { return ruleJson; }
    public void setRuleJson(String ruleJson) { this.ruleJson = ruleJson; }
    public Instant getLastPublishedAt() { return lastPublishedAt; }
    public void setLastPublishedAt(Instant lastPublishedAt) { this.lastPublishedAt = lastPublishedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
