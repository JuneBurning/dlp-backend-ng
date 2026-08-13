package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.Instant;

/** 敏感扫描任务 JPA 实体（表 dlp_scan_tasks）。pathScopes/fileTypes/excludePatterns 存 JSON TEXT。 */
@Entity
@Table(name = "dlp_scan_tasks")
public class ScanTaskEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "execution_mode", length = 32)
    private String executionMode;

    @Column(name = "strategy_mode", length = 32)
    private String strategyMode;

    @Column(name = "evidence_mode", length = 32)
    private String evidenceMode;

    @Column(name = "rule_pack_id", length = 64)
    private String rulePackId;

    @Column(name = "rule_pack_version", length = 32)
    private String rulePackVersion;

    @Column(name = "path_scopes", columnDefinition = "TEXT")
    private String pathScopes;

    @Column(name = "file_types", columnDefinition = "TEXT")
    private String fileTypes;

    @Column(name = "exclude_patterns", columnDefinition = "TEXT")
    private String excludePatterns;

    @Column(name = "agent_ids", columnDefinition = "TEXT")
    private String agentIds;

    @Column(name = "progress", nullable = false)
    private Integer progress;

    @Column(name = "target_count", nullable = false)
    private Integer targetCount;

    @Column(name = "completed_target_count", nullable = false)
    private Integer completedTargetCount;

    @Column(name = "scanned_files", nullable = false)
    private Long scannedFiles;

    @Column(name = "scanned_bytes", nullable = false)
    private Long scannedBytes;

    @Column(name = "finding_count", nullable = false)
    private Integer findingCount;

    @Column(name = "high_risk_finding_count", nullable = false)
    private Integer highRiskFindingCount;

    @Column(name = "total_files")
    private Long totalFiles;

    @Column(name = "total_bytes")
    private Long totalBytes;

    @Column(name = "max_file_size_mb")
    private Integer maxFileSizeMb;

    @Column(name = "max_concurrency")
    private Integer maxConcurrency;

    @Column(name = "report_interval_sec")
    private Integer reportIntervalSec;

    @Column(name = "cron", length = 64)
    private String cron;

    @Column(name = "schedule_at")
    private Instant scheduleAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "last_progress_at")
    private Instant lastProgressAt;

    @Column(name = "created_by", length = 128)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ScanTaskEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getExecutionMode() { return executionMode; }
    public void setExecutionMode(String executionMode) { this.executionMode = executionMode; }
    public String getStrategyMode() { return strategyMode; }
    public void setStrategyMode(String strategyMode) { this.strategyMode = strategyMode; }
    public String getEvidenceMode() { return evidenceMode; }
    public void setEvidenceMode(String evidenceMode) { this.evidenceMode = evidenceMode; }
    public String getRulePackId() { return rulePackId; }
    public void setRulePackId(String rulePackId) { this.rulePackId = rulePackId; }
    public String getRulePackVersion() { return rulePackVersion; }
    public void setRulePackVersion(String rulePackVersion) { this.rulePackVersion = rulePackVersion; }
    public String getPathScopes() { return pathScopes; }
    public void setPathScopes(String pathScopes) { this.pathScopes = pathScopes; }
    public String getFileTypes() { return fileTypes; }
    public void setFileTypes(String fileTypes) { this.fileTypes = fileTypes; }
    public String getExcludePatterns() { return excludePatterns; }
    public void setExcludePatterns(String excludePatterns) { this.excludePatterns = excludePatterns; }
    public String getAgentIds() { return agentIds; }
    public void setAgentIds(String agentIds) { this.agentIds = agentIds; }
    public Integer getProgress() { return progress; }
    public void setProgress(Integer progress) { this.progress = progress; }
    public Integer getTargetCount() { return targetCount; }
    public void setTargetCount(Integer targetCount) { this.targetCount = targetCount; }
    public Integer getCompletedTargetCount() { return completedTargetCount; }
    public void setCompletedTargetCount(Integer completedTargetCount) { this.completedTargetCount = completedTargetCount; }
    public Long getScannedFiles() { return scannedFiles; }
    public void setScannedFiles(Long scannedFiles) { this.scannedFiles = scannedFiles; }
    public Long getScannedBytes() { return scannedBytes; }
    public void setScannedBytes(Long scannedBytes) { this.scannedBytes = scannedBytes; }
    public Integer getFindingCount() { return findingCount; }
    public void setFindingCount(Integer findingCount) { this.findingCount = findingCount; }
    public Integer getHighRiskFindingCount() { return highRiskFindingCount; }
    public void setHighRiskFindingCount(Integer highRiskFindingCount) { this.highRiskFindingCount = highRiskFindingCount; }
    public Long getTotalFiles() { return totalFiles; }
    public void setTotalFiles(Long totalFiles) { this.totalFiles = totalFiles; }
    public Long getTotalBytes() { return totalBytes; }
    public void setTotalBytes(Long totalBytes) { this.totalBytes = totalBytes; }
    public Integer getMaxFileSizeMb() { return maxFileSizeMb; }
    public void setMaxFileSizeMb(Integer maxFileSizeMb) { this.maxFileSizeMb = maxFileSizeMb; }
    public Integer getMaxConcurrency() { return maxConcurrency; }
    public void setMaxConcurrency(Integer maxConcurrency) { this.maxConcurrency = maxConcurrency; }
    public Integer getReportIntervalSec() { return reportIntervalSec; }
    public void setReportIntervalSec(Integer reportIntervalSec) { this.reportIntervalSec = reportIntervalSec; }
    public String getCron() { return cron; }
    public void setCron(String cron) { this.cron = cron; }
    public Instant getScheduleAt() { return scheduleAt; }
    public void setScheduleAt(Instant scheduleAt) { this.scheduleAt = scheduleAt; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
    public Instant getLastProgressAt() { return lastProgressAt; }
    public void setLastProgressAt(Instant lastProgressAt) { this.lastProgressAt = lastProgressAt; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
