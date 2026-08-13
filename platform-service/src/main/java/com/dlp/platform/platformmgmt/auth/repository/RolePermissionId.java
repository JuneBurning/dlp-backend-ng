package com.dlp.platform.platformmgmt.auth.repository;

import java.io.Serializable;
import java.util.Objects;

/**
 * 角色-权限关联复合主键（roleId, permissionCode, tenantId）。
 * 作为 {@link RolePermissionEntity} 的 @IdClass。
 */
public class RolePermissionId implements Serializable {

    private String roleId;
    private String permissionCode;
    private String tenantId;

    public RolePermissionId() {
    }

    public RolePermissionId(String roleId, String permissionCode, String tenantId) {
        this.roleId = roleId;
        this.permissionCode = permissionCode;
        this.tenantId = tenantId;
    }

    public String getRoleId() { return roleId; }
    public void setRoleId(String roleId) { this.roleId = roleId; }
    public String getPermissionCode() { return permissionCode; }
    public void setPermissionCode(String permissionCode) { this.permissionCode = permissionCode; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof RolePermissionId that)) return false;
        return Objects.equals(roleId, that.roleId)
                && Objects.equals(permissionCode, that.permissionCode)
                && Objects.equals(tenantId, that.tenantId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(roleId, permissionCode, tenantId);
    }
}
