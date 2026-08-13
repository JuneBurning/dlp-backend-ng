package com.dlp.platform.platformmgmt.auth.repository;

import java.io.Serializable;
import java.util.Objects;

/**
 * 用户-角色关联复合主键（userId, roleId, tenantId）。复合主键本身即防重复分配（Req 12.4）。
 * 作为 {@link UserRoleEntity} 的 @IdClass，使派生查询可直接用顶层字段名（findByUserIdAndTenantId）。
 */
public class UserRoleId implements Serializable {

    private String userId;
    private String roleId;
    private String tenantId;

    public UserRoleId() {
    }

    public UserRoleId(String userId, String roleId, String tenantId) {
        this.userId = userId;
        this.roleId = roleId;
        this.tenantId = tenantId;
    }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getRoleId() { return roleId; }
    public void setRoleId(String roleId) { this.roleId = roleId; }
    public String getTenantId() { return tenantId; }
    public void setTenantId(String tenantId) { this.tenantId = tenantId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UserRoleId that)) return false;
        return Objects.equals(userId, that.userId)
                && Objects.equals(roleId, that.roleId)
                && Objects.equals(tenantId, that.tenantId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, roleId, tenantId);
    }
}
