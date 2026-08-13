package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * 告警队列 JPA 实体（表 dlp_alerts）。分析师工作面富化 + 工作流字段。
 * alert_store_id 可选关联 OpenSearch AlertStore 中的机器告警。disposal_report 存 JSON TEXT。
 */
@Entity
@Table(name = "dlp_alerts")
public class AlertEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "alert_store_id", length = 64)
    private String alertStoreId;

    @Column(name = "severity", length = 16)
    private String severity;

    @Column(name = "title", nullable = false, length = 512)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "user_account", length = 128)
    private String userAccount;

    @Column(name = "hostname", length = 256)
    private String hostname;

    @Column(name = "source", length = 64)
    private String source;

    @Column(name = "time")
    private Instant time;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "file_path", length = 512)
    private String filePath;

    @Column(name = "file_size")
    private Long fileSize;

    @Column(name = "dest_url", length = 512)
    private String destUrl;

    @Column(name = "rule_id", length = 64)
    private String ruleId;

    @Column(name = "rule_name", length = 128)
    private String ruleName;

    @Column(name = "assignee", length = 128)
    private String assignee;

    @Column(name = "sla_deadline")
    private Instant slaDeadline;

    @Column(name = "group_id", length = 64)
    private String groupId;

    @Column(name = "aggregation_key", length = 128)
    private String aggregationKey;

    @Column(name = "disposal_report", columnDefinition = "TEXT")
    private String disposalReport;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public AlertEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getAlertStoreId() { return alertStoreId; }
    public void setAlertStoreId(String alertStoreId) { this.alertStoreId = alertStoreId; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getUserAccount() { return userAccount; }
    public void setUserAccount(String userAccount) { this.userAccount = userAccount; }
    public String getHostname() { return hostname; }
    public void setHostname(String hostname) { this.hostname = hostname; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public Instant getTime() { return time; }
    public void setTime(Instant time) { this.time = time; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public Long getFileSize() { return fileSize; }
    public void setFileSize(Long fileSize) { this.fileSize = fileSize; }
    public String getDestUrl() { return destUrl; }
    public void setDestUrl(String destUrl) { this.destUrl = destUrl; }
    public String getRuleId() { return ruleId; }
    public void setRuleId(String ruleId) { this.ruleId = ruleId; }
    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }
    public String getAssignee() { return assignee; }
    public void setAssignee(String assignee) { this.assignee = assignee; }
    public Instant getSlaDeadline() { return slaDeadline; }
    public void setSlaDeadline(Instant slaDeadline) { this.slaDeadline = slaDeadline; }
    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }
    public String getAggregationKey() { return aggregationKey; }
    public void setAggregationKey(String aggregationKey) { this.aggregationKey = aggregationKey; }
    public String getDisposalReport() { return disposalReport; }
    public void setDisposalReport(String disposalReport) { this.disposalReport = disposalReport; }
    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
