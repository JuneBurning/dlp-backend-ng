package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * 告警规则 JPA 实体（表 dlp_alert_rules）。嵌套字段存 JSON TEXT，服务层用 ObjectMapper 解析。
 * 对接 apps/web-antd/src/api/dlp/alert-rules.ts 的 AlertRule。
 */
@Entity
@Table(name = "dlp_alert_rules")
public class AlertRuleEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "type", length = 32)
    private String type;

    @Column(name = "severity", length = 16)
    private String severity;

    @Column(name = "lifecycle", nullable = false, length = 16)
    private String lifecycle;

    @Column(name = "enabled", nullable = false)
    private Boolean enabled;

    @Column(name = "version", nullable = false)
    private Integer version;

    @Column(name = "hit_count", nullable = false)
    private Integer hitCount;

    @Column(name = "sources", columnDefinition = "TEXT")
    private String sources;

    @Column(name = "tags", columnDefinition = "TEXT")
    private String tags;

    @Column(name = "condition_group", columnDefinition = "TEXT")
    private String conditionGroup;

    @Column(name = "actions", columnDefinition = "TEXT")
    private String actions;

    @Column(name = "scope", columnDefinition = "TEXT")
    private String scope;

    @Column(name = "governance", columnDefinition = "TEXT")
    private String governance;

    @Column(name = "threshold", columnDefinition = "TEXT")
    private String threshold;

    @Column(name = "time_window", columnDefinition = "TEXT")
    private String timeWindow;

    @Column(name = "mitre_mappings", columnDefinition = "TEXT")
    private String mitreMappings;

    @Column(name = "validation", columnDefinition = "TEXT")
    private String validation;

    @Column(name = "created_by", length = 128)
    private String createdBy;

    @Column(name = "last_updated_by", length = 128)
    private String lastUpdatedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public AlertRuleEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getLifecycle() { return lifecycle; }
    public void setLifecycle(String lifecycle) { this.lifecycle = lifecycle; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public Integer getHitCount() { return hitCount; }
    public void setHitCount(Integer hitCount) { this.hitCount = hitCount; }
    public String getSources() { return sources; }
    public void setSources(String sources) { this.sources = sources; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public String getConditionGroup() { return conditionGroup; }
    public void setConditionGroup(String conditionGroup) { this.conditionGroup = conditionGroup; }
    public String getActions() { return actions; }
    public void setActions(String actions) { this.actions = actions; }
    public String getScope() { return scope; }
    public void setScope(String scope) { this.scope = scope; }
    public String getGovernance() { return governance; }
    public void setGovernance(String governance) { this.governance = governance; }
    public String getThreshold() { return threshold; }
    public void setThreshold(String threshold) { this.threshold = threshold; }
    public String getTimeWindow() { return timeWindow; }
    public void setTimeWindow(String timeWindow) { this.timeWindow = timeWindow; }
    public String getMitreMappings() { return mitreMappings; }
    public void setMitreMappings(String mitreMappings) { this.mitreMappings = mitreMappings; }
    public String getValidation() { return validation; }
    public void setValidation(String validation) { this.validation = validation; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public String getLastUpdatedBy() { return lastUpdatedBy; }
    public void setLastUpdatedBy(String lastUpdatedBy) { this.lastUpdatedBy = lastUpdatedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
