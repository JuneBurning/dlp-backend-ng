package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** 数据分类分类项 JPA 实体（表 dlp_classification_categories）。 */
@Entity
@Table(name = "dlp_classification_categories")
public class ClassificationCategoryEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "parent_id", length = 64)
    private String parentId;

    @Column(name = "level", nullable = false)
    private Integer level;

    @Column(name = "color", length = 32)
    private String color;

    @Column(name = "label_count", nullable = false)
    private Integer labelCount;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ClassificationCategoryEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getParentId() { return parentId; }
    public void setParentId(String parentId) { this.parentId = parentId; }
    public Integer getLevel() { return level; }
    public void setLevel(Integer level) { this.level = level; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public Integer getLabelCount() { return labelCount; }
    public void setLabelCount(Integer labelCount) { this.labelCount = labelCount; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
