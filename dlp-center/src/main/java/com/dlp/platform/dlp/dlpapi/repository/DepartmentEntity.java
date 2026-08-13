package com.dlp.platform.dlp.dlpapi.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** DLP 部门 JPA 实体（表 dlp_departments）。 */
@Entity
@Table(name = "dlp_departments")
public class DepartmentEntity {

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

    @Column(name = "manager_id", length = 64)
    private String managerId;

    @Column(name = "manager_name", length = 128)
    private String managerName;

    @Column(name = "user_count", nullable = false)
    private Integer userCount;

    @Column(name = "avg_risk_score", nullable = false)
    private Integer avgRiskScore;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public DepartmentEntity() {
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
    public String getManagerId() { return managerId; }
    public void setManagerId(String managerId) { this.managerId = managerId; }
    public String getManagerName() { return managerName; }
    public void setManagerName(String managerName) { this.managerName = managerName; }
    public Integer getUserCount() { return userCount; }
    public void setUserCount(Integer userCount) { this.userCount = userCount; }
    public Integer getAvgRiskScore() { return avgRiskScore; }
    public void setAvgRiskScore(Integer avgRiskScore) { this.avgRiskScore = avgRiskScore; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
