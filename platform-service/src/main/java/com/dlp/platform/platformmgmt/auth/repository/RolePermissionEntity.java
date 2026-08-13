package com.dlp.platform.platformmgmt.auth.repository;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/**
 * 角色-权限关联 JPA 实体（表 platform_role_permissions）。
 * 标准 RBAC：角色与权限多对多，通过本表关联。复合主键 (roleId, permissionCode, tenantId)。
 */
@Entity
@Table(name = "platform_role_permissions")
@IdClass(RolePermissionId.class)
public class RolePermissionEntity {

    @Id
    @Column(name = "role_id", length = 64)
    private String roleId;

    @Id
    @Column(name = "permission_code", length = 64)
    private String permissionCode;

    @Id
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    public RolePermissionEntity() {
    }

    public String getRoleId() { return roleId; }
    public void setRoleId(String roleId) { this.roleId = roleId; }
    public String getPermissionCode() { return permissionCode; }
    public void setPermissionCode(String permissionCode) { this.permissionCode = permissionCode; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }
}
