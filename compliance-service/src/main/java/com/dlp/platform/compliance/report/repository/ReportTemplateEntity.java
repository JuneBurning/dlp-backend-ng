package com.dlp.platform.compliance.report.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 报表模板 JPA 实体（表 compliance_report_templates）。JSON 列存 TEXT。 */
@Entity
@Table(name = "compliance_report_templates")
public class ReportTemplateEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", nullable = false, length = 256)
    private String name;

    @Column(name = "description")
    private String description;

    @Column(name = "category", nullable = false, length = 32)
    private String category;

    @Column(name = "applicable_regulations")
    private String applicableRegulations;   // JSON: string[]

    @Column(name = "formats")
    private String formats;                 // JSON: string[] (PDF|DOCX|XLSX|HTML)

    @Column(name = "estimated_pages", nullable = false)
    private int estimatedPages;

    @Column(name = "last_generated_at")
    private Instant lastGeneratedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ReportTemplateEntity() {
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
    public String getApplicableRegulations() { return applicableRegulations; }
    public void setApplicableRegulations(String applicableRegulations) { this.applicableRegulations = applicableRegulations; }
    public String getFormats() { return formats; }
    public void setFormats(String formats) { this.formats = formats; }
    public int getEstimatedPages() { return estimatedPages; }
    public void setEstimatedPages(int estimatedPages) { this.estimatedPages = estimatedPages; }
    public Instant getLastGeneratedAt() { return lastGeneratedAt; }
    public void setLastGeneratedAt(Instant lastGeneratedAt) { this.lastGeneratedAt = lastGeneratedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
