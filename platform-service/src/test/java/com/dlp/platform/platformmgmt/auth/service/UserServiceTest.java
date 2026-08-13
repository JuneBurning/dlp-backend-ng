package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.api.UserApi;
import com.dlp.platform.platformmgmt.auth.api.UserApi.CreateUserPayload;
import com.dlp.platform.platformmgmt.auth.api.UserApi.SystemUser;
import com.dlp.platform.platformmgmt.auth.api.UserApi.UpdateUserPayload;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 用户管理服务测试（迁移自旧 PlatformServiceTest.assignRole 用例，Req 12.3/12.4 + 补全 list/create/update/delete/getById）。
 * 标准 RBAC：assignRolesToUser 与 create/update 走 platform_user_roles 多对多。H2，data.sql 播种 5 角色。
 */
@SpringBootTest
@Transactional
class UserServiceTest {

    @Autowired UserService userService;
    @Autowired UserJpaRepository userRepo;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext("t-default", "test-req"));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    // --- assignRoles（既有） ---

    @Test
    void assignRoles_roleNotExist_rejected() {
        UserEntity u = createUser("u-test-role-not-exist");
        assertThatThrownBy(() -> userService.assignRolesToUser(u.getId(), List.of("nonexistent_role"), null, null))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.NOT_FOUND);
    }

    @Test
    void assignRoles_duplicate_rejected() {
        UserEntity u = createUser("u-test-dup");
        userService.assignRolesToUser(u.getId(), List.of("analyst"), null, null);
        assertThatThrownBy(() -> userService.assignRolesToUser(u.getId(), List.of("analyst"), null, null))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.DUPLICATE);
    }

    @Test
    void assignRoles_happy() {
        UserEntity u = createUser("u-test-happy");
        var result = userService.assignRolesToUser(u.getId(), List.of("analyst"), null, null);
        assertThat(result.userId()).isEqualTo(u.getId());
        assertThat(result.roles()).contains("analyst");
    }

    @Test
    void assignRoles_userNotExist_rejected() {
        assertThatThrownBy(() -> userService.assignRolesToUser("nonexistent-user", List.of("analyst"), null, null))
                .isInstanceOf(NotFoundException.class);
    }

    // --- create ---

    @Test
    void create_happy_assignsRoles() {
        SystemUser dto = userService.create(new CreateUserPayload(
                "u-create-" + System.nanoTime(), "Alice", "alice@x.com", "13900001234",
                List.of("analyst"), "安全部", "Passw0rd!"), null, null);
        assertThat(dto.roles()).contains("analyst");
        assertThat(dto.status()).isEqualTo("active");
        assertThat(dto.username()).startsWith("u-create-");
    }

    @Test
    void create_duplicateUsername_rejected() {
        String username = "u-dup-" + System.nanoTime();
        userService.create(new CreateUserPayload(username, "X", null, null, List.of("analyst"), null, "Passw0rd!"), null, null);
        assertThatThrownBy(() -> userService.create(new CreateUserPayload(username, "Y", null, null, List.of("analyst"), null, "Passw0rd!"), null, null))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.DUPLICATE);
    }

    @Test
    void create_weakPassword_rejected() {
        assertThatThrownBy(() -> userService.create(new CreateUserPayload(
                "u-weak-" + System.nanoTime(), "X", null, null, List.of("analyst"), null, "123"), null, null))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void create_unknownRole_rejected() {
        assertThatThrownBy(() -> userService.create(new CreateUserPayload(
                "u-badrole-" + System.nanoTime(), "X", null, null, List.of("nonexistent"), null, "Passw0rd!"), null, null))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.NOT_FOUND);
    }

    // --- list ---

    @Test
    void list_returnsPaginatedItemsWithStatsAndTenantIsolation() {
        // 在 t-default 建几个用户
        createUser("u-list-a");
        createUser("u-list-b");
        UserApi.UserListResult result = userService.list(1, 10, null, null, null, null);
        assertThat(result.total()).isGreaterThanOrEqualTo(2);
        assertThat(result.items()).hasSizeLessThanOrEqualTo(10);
        // stats 字段齐全
        assertThat(result.stats().total()).isEqualTo(result.total());
        assertThat(result.stats().noMfa()).isGreaterThanOrEqualTo(2);

        // 切到空租户：看不到上述用户
        TenantContextHolder.set(new TenantContext("t-other", "test-iso"));
        UserApi.UserListResult other = userService.list(1, 10, null, null, null, null);
        assertThat(other.items()).extracting(SystemUser::username)
                .doesNotContain("u-list-a", "u-list-b");
    }

    @Test
    void list_keywordAndStatusAndMfaFilters() {
        createUser("u-kw-alice");
        UserApi.UserListResult result = userService.list(1, 100, "kw-alice", null, null, null);
        assertThat(result.items()).extracting(SystemUser::username).contains("u-kw-alice");

        // mfaEnabled=true 过滤：刚建用户未启 MFA，应不命中
        UserApi.UserListResult mfa = userService.list(1, 100, "kw-alice", null, null, "true");
        assertThat(mfa.items()).extracting(SystemUser::username).doesNotContain("u-kw-alice");
        // mfaEnabled=false 命中
        UserApi.UserListResult noMfa = userService.list(1, 100, "kw-alice", null, null, "false");
        assertThat(noMfa.items()).extracting(SystemUser::username).contains("u-kw-alice");
    }

    @Test
    void list_roleFilter() {
        UserEntity u = createUser("u-rolefilter");
        userService.assignRolesToUser(u.getId(), List.of("analyst"), null, null);
        UserApi.UserListResult result = userService.list(1, 100, "rolefilter", "analyst", null, null);
        assertThat(result.items()).extracting(SystemUser::username).contains("u-rolefilter");
        // 用其它角色过滤不应命中
        UserApi.UserListResult other = userService.list(1, 100, "rolefilter", "auditor", null, null);
        assertThat(other.items()).extracting(SystemUser::username).doesNotContain("u-rolefilter");
    }

    // --- getById ---

    @Test
    void getById_happy() {
        UserEntity u = createUser("u-getbyid");
        SystemUser dto = userService.getById(u.getId());
        assertThat(dto.id()).isEqualTo(u.getId());
        assertThat(dto.username()).isEqualTo("u-getbyid");
    }

    @Test
    void getById_notFound_rejected() {
        assertThatThrownBy(() -> userService.getById("nonexistent-id"))
                .isInstanceOf(NotFoundException.class);
    }

    // --- update ---

    @Test
    void update_happy_changesFieldsAndRoles() {
        UserEntity u = createUser("u-update");
        SystemUser dto = userService.update(u.getId(),
                new UpdateUserPayload("新名字", "new@x.com", "13900000000", List.of("auditor"), "安全部", "disabled"),
                null, null);
        assertThat(dto.fullName()).isEqualTo("新名字");
        assertThat(dto.email()).isEqualTo("new@x.com");
        assertThat(dto.status()).isEqualTo("disabled");
        assertThat(dto.roles()).containsExactly("auditor");
    }

    @Test
    void update_userNotFound_rejected() {
        assertThatThrownBy(() -> userService.update("nonexistent-id",
                new UpdateUserPayload(null, null, null, List.of("analyst"), null, null), null, null))
                .isInstanceOf(NotFoundException.class);
    }

    // --- delete ---

    @Test
    void delete_happy_removesUser() {
        UserEntity u = createUser("u-delete");
        userService.delete(u.getId(), null, null);
        assertThat(userRepo.findById(u.getId())).isEmpty();
    }

    @Test
    void delete_userNotFound_rejected() {
        assertThatThrownBy(() -> userService.delete("nonexistent-id", null, null))
                .isInstanceOf(NotFoundException.class);
    }

    private UserEntity createUser(String username) {
        UserEntity e = new UserEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId("t-default");
        e.setUsername(username);
        e.setPasswordHash("$2a$10$dummyhashplaceholderhashhashhashhashhashhashhash");
        e.setStatus("active");
        e.setMfaEnabled(false);
        e.setLoginFailCount(0);
        e.setRiskScore(0);
        e.setCreatedAt(Instant.now());
        e.setUpdatedAt(Instant.now());
        return userRepo.save(e);
    }
}
