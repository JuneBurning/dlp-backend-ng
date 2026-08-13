package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.Instant;

/** 扫描规则包 JPA 实体（表 dlp_scan_rule_packs）。嵌套字段存 JSON TEXT。 */
@Entity
@Table(name = "dlp_scan_rule_packs")
public class ScanRulePackEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "category", length = 32)
    private String category;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "version", nullable = false, length = 32)
    private String version;

    @Column(name = "rules", columnDefinition = "TEXT")
    private String rules;

    @Column(name = "approval", columnDefinition = "TEXT")
    private String approval;

    @Column(name = "compatible_engines", columnDefinition = "TEXT")
    private String compatibleEngines;

    @Column(name = "data_sources", columnDefinition = "TEXT")
    private String dataSources;

    @Column(name = "sensitivity_level", length = 32)
    private String sensitivityLevel;

    @Column(name = "false_positive_strategy", length = 256)
    private String falsePositiveStrategy;

    @Column(name = "last_test_result", columnDefinition = "TEXT")
    private String lastTestResult;

    @Column(name = "logic_mode", nullable = false, length = 16)
    private String logicMode;

    @Column(name = "published_version", length = 32)
    private String publishedVersion;

    @Column(name = "rollout", columnDefinition = "TEXT")
    private String rollout;

    @Column(name = "trigger_actions", columnDefinition = "TEXT")
    private String triggerActions;

    @Column(name = "schedule", length = 64)
    private String schedule;

    @Column(name = "created_by", length = 128)
    private String createdBy;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "hit_count_7d", nullable = false)
    private Integer hitCount7d;

    @Column(name = "accuracy")
    private Double accuracy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ScanRulePackEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getVersion() { return version; }
    public void setVersion(String version) { this.version = version; }
    public String getRules() { return rules; }
    public void setRules(String rules) { this.rules = rules; }
    public String getApproval() { return approval; }
    public void setApproval(String approval) { this.approval = approval; }
    public String getCompatibleEngines() { return compatibleEngines; }
    public void setCompatibleEngines(String compatibleEngines) { this.compatibleEngines = compatibleEngines; }
    public String getDataSources() { return dataSources; }
    public void setDataSources(String dataSources) { this.dataSources = dataSources; }
    public String getSensitivityLevel() { return sensitivityLevel; }
    public void setSensitivityLevel(String sensitivityLevel) { this.sensitivityLevel = sensitivityLevel; }
    public String getFalsePositiveStrategy() { return falsePositiveStrategy; }
    public void setFalsePositiveStrategy(String falsePositiveStrategy) { this.falsePositiveStrategy = falsePositiveStrategy; }
    public String getLastTestResult() { return lastTestResult; }
    public void setLastTestResult(String lastTestResult) { this.lastTestResult = lastTestResult; }
    public String getLogicMode() { return logicMode; }
    public void setLogicMode(String logicMode) { this.logicMode = logicMode; }
    public String getPublishedVersion() { return publishedVersion; }
    public void setPublishedVersion(String publishedVersion) { this.publishedVersion = publishedVersion; }
    public String getRollout() { return rollout; }
    public void setRollout(String rollout) { this.rollout = rollout; }
    public String getTriggerActions() { return triggerActions; }
    public void setTriggerActions(String triggerActions) { this.triggerActions = triggerActions; }
    public String getSchedule() { return schedule; }
    public void setSchedule(String schedule) { this.schedule = schedule; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    public Integer getHitCount7d() { return hitCount7d; }
    public void setHitCount7d(Integer hitCount7d) { this.hitCount7d = hitCount7d; }
    public Double getAccuracy() { return accuracy; }
    public void setAccuracy(Double accuracy) { this.accuracy = accuracy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
