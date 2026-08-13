package com.dlp.platform.soar.repository;

import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.soar.domain.PlaybookRun;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** PlaybookRun（job）JPA 实体（表 soar_jobs）。status 存 JobStatus.code。 */
@Entity
@Table(name = "soar_jobs")
public class PlaybookRunEntity {

    @Id
    @Column(name = "job_id", length = 64)
    private String jobId;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "playbook_id", length = 64)
    private String playbookId;

    @Column(name = "incident_id", length = 64)
    private String incidentId;

    @Column(name = "status", length = 32)
    private String status;

    @Column(name = "total_steps", nullable = false)
    private Integer totalSteps;

    @Column(name = "completed_steps", nullable = false)
    private Integer completedSteps;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    public PlaybookRunEntity() {
    }

    public static PlaybookRunEntity of(PlaybookRun r) {
        PlaybookRunEntity e = new PlaybookRunEntity();
        e.jobId = r.jobId();
        e.tenantId = r.tenantId();
        e.playbookId = r.playbookId();
        e.incidentId = r.incidentId();
        e.status = r.status() == null ? null : r.status().getCode();
        e.totalSteps = r.totalSteps();
        e.completedSteps = r.completedSteps();
        e.lastError = r.lastError();
        e.startedAt = r.startedAt();
        e.finishedAt = r.finishedAt();
        return e;
    }

    public PlaybookRun toDomain() {
        JobStatus st = status == null ? null : JobStatus.fromCode(status);
        return new PlaybookRun(jobId, tenantId, playbookId, incidentId, st,
                totalSteps == null ? 0 : totalSteps, completedSteps == null ? 0 : completedSteps,
                lastError, startedAt, finishedAt);
    }

    public String getJobId() { return jobId; }
    public void setJobId(String jobId) { this.jobId = jobId; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getPlaybookId() { return playbookId; }
    public void setPlaybookId(String playbookId) { this.playbookId = playbookId; }
    public String getIncidentId() { return incidentId; }
    public void setIncidentId(String incidentId) { this.incidentId = incidentId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getTotalSteps() { return totalSteps; }
    public void setTotalSteps(Integer totalSteps) { this.totalSteps = totalSteps; }
    public Integer getCompletedSteps() { return completedSteps; }
    public void setCompletedSteps(Integer completedSteps) { this.completedSteps = completedSteps; }
    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
}
