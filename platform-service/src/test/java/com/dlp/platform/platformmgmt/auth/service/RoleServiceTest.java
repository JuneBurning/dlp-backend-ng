package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.api.RoleApi.CreateRolePayload;
import com.dlp.platform.platformmgmt.auth.api.RoleApi.RoleDto;
import com.dlp.platform.platformmgmt.auth.api.RoleApi.RoleListResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 角色管理服务测试（H2，data.sql 播种 5 内置角色/41 权限码/super_admin→*）。
 * 覆盖 list（租户隔离+聚合）、create（正常/重复 id/未知权限码）。
 */
@SpringBootTest
@Transactional
class RoleServiceTest {

    @Autowired RoleService roleService;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext("t-default", "test-role"));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @Test
    void list_returnsSeededBuiltinRolesWithAggregatedPerms() {
        RoleListResult result = roleService.list();
        assertThat(result.total()).isGreaterThanOrEqualTo(5);
        // super_admin 内置、强制 MFA、权限为 ["*"]
        RoleDto superAdmin = result.items().stream().filter(r -> "super_admin".equals(r.id())).findFirst().orElseThrow();
        assertThat(superAdmin.builtIn()).isTrue();
        assertThat(superAdmin.forceMfa()).isTrue();
        assertThat(superAdmin.permissions()).contains("*");
        // analyst 等其它内置角色也在
        assertThat(result.items()).extracting(RoleDto::id).contains("analyst", "auditor", "readonly", "security_admin");
    }

    @Test
    void list_tenantIsolation_otherTenantRolesNotVisible() {
        // 切到另一个空租户，应看不到 t-default 的内置角色
        TenantContextHolder.set(new TenantContext("t-other", "test-role-iso"));
        RoleListResult result = roleService.list();
        assertThat(result.items()).extracting(RoleDto::id).doesNotContain("super_admin");
    }

    @Test
    void create_happy_returnsDtoWithPermissions() {
        String id = "r-custom-" + System.nanoTime();
        RoleDto dto = roleService.create(
                new CreateRolePayload(id, "自定义角色", "测试", false, List.of("dashboard:view", "alerts:view")),
                null, null);
        assertThat(dto.id()).isEqualTo(id);
        assertThat(dto.builtIn()).isFalse();
        assertThat(dto.forceMfa()).isFalse();
        assertThat(dto.permissions()).containsExactlyInAnyOrder("dashboard:view", "alerts:view");
        assertThat(dto.userCount()).isZero();

        // list 中可见
        assertThat(roleService.list().items()).extracting(RoleDto::id).contains(id);
    }

    @Test
    void create_duplicateId_rejected() {
        assertThatThrownBy(() -> roleService.create(
                new CreateRolePayload("super_admin", "重复", "x", false, List.of()), null, null))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.DUPLICATE);
    }

    @Test
    void create_unknownPermissionCode_rejected() {
        assertThatThrownBy(() -> roleService.create(
                new CreateRolePayload("r-bad-" + System.nanoTime(), "坏角色", "x", false, List.of("nonexistent:perm")),
                null, null))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.VALIDATION_FAILED);
    }
}
