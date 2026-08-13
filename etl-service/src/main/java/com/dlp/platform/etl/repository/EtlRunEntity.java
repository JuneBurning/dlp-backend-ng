package com.dlp.platform.etl.repository;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** ETL 运行历史实体（PostgreSQL；H2 PG 模式兼容）。runId 为主键。 */
@Entity
@Table(name = "etl_runs")
public class EtlRunEntity {

    @Id
    private String runId;
    private String tenantId;
    private String sourceType;
    private Instant startedAt;
    private Instant finishedAt;
    private String status;
    private Long accepted;
    private Long rejected;
    private String errors;

    public EtlRunEntity() {
    }

    public EtlRunEntity(String runId, String tenantId, String sourceType, Instant startedAt,
                        Instant finishedAt, String status, Long accepted, Long rejected, String errors) {
        this.runId = runId;
        this.tenantId = tenantId;
        this.sourceType = sourceType;
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.status = status;
        this.accepted = accepted;
        this.rejected = rejected;
        this.errors = errors;
    }

    public static EtlRunEntity of(EtlRunStore.EtlRun r) {
        return new EtlRunEntity(r.runId(), r.tenantId(), r.sourceType(), r.startedAt(),
                r.finishedAt(), r.status(), r.accepted(), r.rejected(), r.errors());
    }

    public EtlRunStore.EtlRun toDomain() {
        return new EtlRunStore.EtlRun(runId, tenantId, sourceType, startedAt, finishedAt,
                status, accepted == null ? 0 : accepted, rejected == null ? 0 : rejected, errors);
    }

    public String getRunId() { return runId; }
    public void setRunId(String runId) { this.runId = runId; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getAccepted() { return accepted; }
    public void setAccepted(Long accepted) { this.accepted = accepted; }
    public Long getRejected() { return rejected; }
    public void setRejected(Long rejected) { this.rejected = rejected; }
    public String getErrors() { return errors; }
    public void setErrors(String errors) { this.errors = errors; }
}
