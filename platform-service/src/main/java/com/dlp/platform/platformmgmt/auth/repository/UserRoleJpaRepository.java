package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/**
 * 用户-角色关联仓储（标准 RBAC 多对多）。
 * 派生查询直接访问 {@link UserRoleId} 的字段（Spring Data 穿透 @EmbeddedId）。
 */
public interface UserRoleJpaRepository extends JpaRepository<UserRoleEntity, UserRoleId> {

    /** 用户持有的角色列表（登录签 token roles / /api/user/info 用）。 */
    List<UserRoleEntity> findByUserIdAndTenantId(String userId, String tenantId);

    /** 某角色下的所有分配记录（角色 userCount / 用户列表按角色过滤用）。 */
    List<UserRoleEntity> findByTenantIdAndRoleId(String tenantId, String roleId);

    /** 批量查多用户的角色分配（用户列表避免 N+1）。 */
    List<UserRoleEntity> findByTenantIdAndUserIdIn(String tenantId, Collection<String> userIds);

    /** 统计某角色用户数。 */
    long countByTenantIdAndRoleId(String tenantId, String roleId);

    /** 全量替换某用户的角色时先清空（update 语义用）。返回删除行数。 */
    long deleteByTenantIdAndUserId(String tenantId, String userId);
}
