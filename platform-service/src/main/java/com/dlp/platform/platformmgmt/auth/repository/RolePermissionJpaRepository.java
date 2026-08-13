package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/**
 * 角色-权限关联仓储（标准 RBAC 多对多）。
 * 派生查询直接访问 {@link RolePermissionId} 的字段。
 */
public interface RolePermissionJpaRepository extends JpaRepository<RolePermissionEntity, RolePermissionId> {

    /** 某角色的权限码列表（RoleDto.permissions / 鉴权聚合用）。 */
    List<RolePermissionEntity> findByTenantIdAndRoleId(String tenantId, String roleId);

    /** 批量查多角色的权限码（鉴权聚合：user_roles → role_permissions）。 */
    List<RolePermissionEntity> findByTenantIdAndRoleIdIn(String tenantId, Collection<String> roleIds);

    /** 全量替换某角色的权限时先清空（角色更新用）。返回删除行数。 */
    long deleteByTenantIdAndRoleId(String tenantId, String roleId);
}
