package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.Instant;

/** 检测规则 JPA 实体（表 dlp_detection_rules）。嵌套字段存 JSON TEXT。 */
@Entity
@Table(name = "dlp_detection_rules")
public class DetectionRuleEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @Column(name = "type", length = 32)
    private String type;

    @Column(name = "group_id", length = 64)
    private String groupId;

    @Column(name = "severity", length = 16)
    private String severity;

    @Column(name = "enabled", nullable = false)
    private Boolean enabled;

    @Column(name = "pattern", columnDefinition = "TEXT")
    private String pattern;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "confidence")
    private Double confidence;

    @Column(name = "context_rules", columnDefinition = "TEXT")
    private String contextRules;

    @Column(name = "exclusion_rules", columnDefinition = "TEXT")
    private String exclusionRules;

    @Column(name = "scope", columnDefinition = "TEXT")
    private String scope;

    @Column(name = "test_stats", columnDefinition = "TEXT")
    private String testStats;

    @Column(name = "validators", columnDefinition = "TEXT")
    private String validators;

    @Column(name = "hit_count", nullable = false)
    private Integer hitCount;

    @Column(name = "lifecycle", nullable = false, length = 16)
    private String lifecycle;

    @Column(name = "version", nullable = false, length = 32)
    private String version;

    @Column(name = "updated_by", length = 128)
    private String updatedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public DetectionRuleEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
    public String getPattern() { return pattern; }
    public void setPattern(String pattern) { this.pattern = pattern; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Double getConfidence() { return confidence; }
    public void setConfidence(Double confidence) { this.confidence = confidence; }
    public String getContextRules() { return contextRules; }
    public void setContextRules(String contextRules) { this.contextRules = contextRules; }
    public String getExclusionRules() { return exclusionRules; }
    public void setExclusionRules(String exclusionRules) { this.exclusionRules = exclusionRules; }
    public String getScope() { return scope; }
    public void setScope(String scope) { this.scope = scope; }
    public String getTestStats() { return testStats; }
    public void setTestStats(String testStats) { this.testStats = testStats; }
    public String getValidators() { return validators; }
    public void setValidators(String validators) { this.validators = validators; }
    public Integer getHitCount() { return hitCount; }
    public void setHitCount(Integer hitCount) { this.hitCount = hitCount; }
    public String getLifecycle() { return lifecycle; }
    public void setLifecycle(String lifecycle) { this.lifecycle = lifecycle; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
