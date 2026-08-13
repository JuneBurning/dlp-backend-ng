package com.dlp.platform.platformmgmt.auth.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * 用户-角色关联 JPA 实体（表 platform_user_roles）。
 * 标准 RBAC：用户与角色多对多，通过本表关联。复合主键 (userId, roleId, tenantId)。
 * 用 @IdClass（而非 @EmbeddedId）使 Spring Data 派生查询可直接用顶层字段名。
 */
@Entity
@Table(name = "platform_user_roles")
@IdClass(UserRoleId.class)
public class UserRoleEntity {

    @Id
    @Column(name = "user_id", length = 64)
    private String userId;

    @Id
    @Column(name = "role_id", length = 64)
    private String roleId;

    @Id
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    public UserRoleEntity() {
    }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getRoleId() { return roleId; }
    public void setRoleId(String roleId) { this.roleId = roleId; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
    public Instant getAssignedAt() { return assignedAt; }
    public void setAssignedAt(Instant assignedAt) { this.assignedAt = assignedAt; }
}
