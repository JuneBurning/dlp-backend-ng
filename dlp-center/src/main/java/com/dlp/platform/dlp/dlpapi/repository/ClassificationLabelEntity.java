package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.Instant;

/** 数据分类标签 JPA 实体（表 dlp_classification_labels）。 */
@Entity
@Table(name = "dlp_classification_labels")
public class ClassificationLabelEntity {

    @Id
    @Column(name = "id", length = 64)
    private String id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "category_id", nullable = false, length = 64)
    private String categoryId;

    @Column(name = "name", nullable = false, length = 128)
    private String name;

    @Column(name = "sensitivity", length = 16)
    private String sensitivity;

    @Column(name = "color", length = 32)
    private String color;

    @Column(name = "rule_ids", columnDefinition = "TEXT")
    private String ruleIds;

    @Column(name = "hit_count_30d", nullable = false)
    private Integer hitCount30d;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ClassificationLabelEntity() {
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public String getCategoryId() { return categoryId; }
    public void setCategoryId(String categoryId) { this.categoryId = categoryId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSensitivity() { return sensitivity; }
    public void setSensitivity(String sensitivity) { this.sensitivity = sensitivity; }
    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }
    public String getRuleIds() { return ruleIds; }
    public void setRuleIds(String ruleIds) { this.ruleIds = ruleIds; }
    public Integer getHitCount30d() { return hitCount30d; }
    public void setHitCount30d(Integer hitCount30d) { this.hitCount30d = hitCount30d; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
