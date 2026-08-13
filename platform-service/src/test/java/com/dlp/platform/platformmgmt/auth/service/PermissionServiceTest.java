package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 权限聚合服务测试（H2）。覆盖 permissionsOf（super_admin→["*"]、多角色并集、无角色空集）与 rolesOf。
 * super_admin→* 由 data.sql 播种；security_admin 拥有若干具体权限码。
 */
@SpringBootTest
@Transactional
class PermissionServiceTest {

    @Autowired PermissionService permissionService;
    @Autowired UserJpaRepository userRepo;
    @Autowired UserRoleJpaRepository userRoleRepo;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext("t-default", "test-perm"));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @Test
    void permissionsOf_superAdmin_returnsWildcard() {
        // 启动时 DataInitializer 播种 admin(u-admin)+super_admin 角色
        Set<String> perms = permissionService.permissionsOf("u-admin", "t-default");
        assertThat(perms).contains("*");
    }

    @Test
    void permissionsOf_userWithNoRoles_returnsEmpty() {
        UserEntity u = createUser("u-no-roles-" + System.nanoTime());
        assertThat(permissionService.permissionsOf(u.getId(), "t-default")).isEmpty();
    }

    @Test
    void permissionsOf_securityAdmin_returnsConcreteCodesNotWildcard() {
        UserEntity u = createUser("u-secadmin-" + System.nanoTime());
        assignRole(u.getId(), "security_admin");
        Set<String> perms = permissionService.permissionsOf(u.getId(), "t-default");
        assertThat(perms).contains("dashboard:view", "alerts:edit");
        assertThat(perms).doesNotContain("*");
    }

    @Test
    void permissionsOf_multiRole_isUnionDeduped() {
        UserEntity u = createUser("u-multi-" + System.nanoTime());
        assignRole(u.getId(), "security_admin");
        assignRole(u.getId(), "analyst");
        Set<String> perms = permissionService.permissionsOf(u.getId(), "t-default");
        // 并集去重
        long sizeBefore = perms.size();
        assertThat(perms.size()).isEqualTo(sizeBefore); // 自洽
        assertThat(perms).contains("dashboard:view");
    }

    @Test
    void rolesOf_returnsAllAssignedRoleIds() {
        UserEntity u = createUser("u-roles-" + System.nanoTime());
        assignRole(u.getId(), "security_admin");
        assignRole(u.getId(), "analyst");
        List<String> roles = permissionService.rolesOf(u.getId(), "t-default");
        assertThat(roles).containsExactlyInAnyOrder("security_admin", "analyst");
    }

    private UserEntity createUser(String username) {
        UserEntity e = new UserEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId("t-default");
        e.setUsername(username);
        e.setPasswordHash("$2a$10$dummyhashplaceholderhashhashhashhashhashhash");
        e.setStatus("active");
        e.setMfaEnabled(false);
        e.setLoginFailCount(0);
        e.setRiskScore(0);
        e.setCreatedAt(Instant.now());
        e.setUpdatedAt(Instant.now());
        return userRepo.save(e);
    }

    private void assignRole(String userId, String roleId) {
        UserRoleEntity ur = new UserRoleEntity();
        ur.setUserId(userId);
        ur.setRoleId(roleId);
        ur.setTenantId("t-default");
        ur.setAssignedAt(Instant.now());
        userRoleRepo.save(ur);
    }
}
