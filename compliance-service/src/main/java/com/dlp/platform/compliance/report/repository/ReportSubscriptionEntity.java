package com.dlp.platform.compliance.report.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 报表订阅 JPA 实体（表 compliance_report_subscriptions）。recipients 存 JSON TEXT。 */
@Entity
@Table(name = "compliance_report_subscriptions")
public class ReportSubscriptionEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "template_id", nullable = false, length = 64)
    private String templateId;

    @Column(name = "cron", nullable = false, length = 128)
    private String cron;

    @Column(name = "cron_label", length = 256)
    private String cronLabel;

    @Column(name = "recipients")
    private String recipients;   // JSON: string[]

    @Column(name = "format", nullable = false, length = 16)
    private String format;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_sent_at")
    private Instant lastSentAt;

    @Column(name = "next_send_at")
    private Instant nextSendAt;

    public ReportSubscriptionEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getTemplateId() { return templateId; }
    public void setTemplateId(String templateId) { this.templateId = templateId; }
    public String getCron() { return cron; }
    public void setCron(String cron) { this.cron = cron; }
    public String getCronLabel() { return cronLabel; }
    public void setCronLabel(String cronLabel) { this.cronLabel = cronLabel; }
    public String getRecipients() { return recipients; }
    public void setRecipients(String recipients) { this.recipients = recipients; }
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getLastSentAt() { return lastSentAt; }
    public void setLastSentAt(Instant lastSentAt) { this.lastSentAt = lastSentAt; }
    public Instant getNextSendAt() { return nextSendAt; }
    public void setNextSendAt(Instant nextSendAt) { this.nextSendAt = nextSendAt; }
}
