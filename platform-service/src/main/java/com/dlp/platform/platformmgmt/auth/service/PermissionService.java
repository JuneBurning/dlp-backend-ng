package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.platformmgmt.auth.repository.RolePermissionJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleJpaRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 权限聚合服务：按 userId 聚合其全部角色的权限码集合（user_roles → role_permissions）。
 * 供 {@code RequirePermissionInterceptor}（接口级鉴权）与 {@code /api/auth/codes} 共用。
 *
 * <p>鉴权一律以 userId 实时查库为准，不信任 token 中的 roles，
 * 确保角色重分配/角色权限变更在下一请求即生效（无需重签 token）。
 */
@Service
public class PermissionService {

    private final UserRoleJpaRepository userRoleRepo;
    private final RolePermissionJpaRepository rolePermRepo;

    public PermissionService(UserRoleJpaRepository userRoleRepo, RolePermissionJpaRepository rolePermRepo) {
        this.userRoleRepo = userRoleRepo;
        this.rolePermRepo = rolePermRepo;
    }

    /** 用户当前的全部权限码（去重）。super_admin → ["*"]。 */
    public Set<String> permissionsOf(String userId, String tenantId) {
        List<UserRoleEntity> userRoles = userRoleRepo.findByUserIdAndTenantId(userId, tenantId);
        if (userRoles.isEmpty()) {
            return Set.of();
        }
        List<String> roleIds = userRoles.stream().map(e -> e.getRoleId()).toList();
        return rolePermRepo.findByTenantIdAndRoleIdIn(tenantId, roleIds).stream()
                .map(e -> e.getPermissionCode())
                .collect(Collectors.toSet());
    }

    /** 用户当前的角色列表（多角色）。 */
    public List<String> rolesOf(String userId, String tenantId) {
        return userRoleRepo.findByUserIdAndTenantId(userId, tenantId).stream()
                .map(e -> e.getRoleId()).toList();
    }
}
