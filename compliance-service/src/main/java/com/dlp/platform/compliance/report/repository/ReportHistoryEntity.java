package com.dlp.platform.compliance.report.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 报表历史 JPA 实体（表 compliance_report_history）。 */
@Entity
@Table(name = "compliance_report_history")
public class ReportHistoryEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "template_id", nullable = false, length = 64)
    private String templateId;

    @Column(name = "template_name", length = 256)
    private String templateName;

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    @Column(name = "generated_by", length = 128)
    private String generatedBy;

    @Column(name = "size", length = 32)
    private String size;

    @Column(name = "format", nullable = false, length = 16)
    private String format;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "download_url", length = 512)
    private String downloadUrl;

    @Column(name = "category", nullable = false, length = 32)
    private String category;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ReportHistoryEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getTemplateId() { return templateId; }
    public void setTemplateId(String templateId) { this.templateId = templateId; }
    public String getTemplateName() { return templateName; }
    public void setTemplateName(String templateName) { this.templateName = templateName; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Instant getGeneratedAt() { return generatedAt; }
    public void setGeneratedAt(Instant generatedAt) { this.generatedAt = generatedAt; }
    public String getGeneratedBy() { return generatedBy; }
    public void setGeneratedBy(String generatedBy) { this.generatedBy = generatedBy; }
    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }
    public String getFormat() { return format; }
    public void setFormat(String format) { this.format = format; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getDownloadUrl() { return downloadUrl; }
    public void setDownloadUrl(String downloadUrl) { this.downloadUrl = downloadUrl; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
