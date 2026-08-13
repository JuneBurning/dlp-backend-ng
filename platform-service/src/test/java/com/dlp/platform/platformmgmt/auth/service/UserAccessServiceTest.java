package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.ChangePasswordRequest;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.UserInfo;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.web.CurrentUser;
import com.dlp.platform.platformmgmt.auth.web.CurrentUserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 当前用户信息服务测试（H2）。覆盖 currentUserInfo（字段映射/用户不存在）、currentAccessCodes、
 * 以及 A2 新增的 changePassword（旧密码错误/复杂度不足/正常改密后 hash 变更）。
 * admin 账号由 DataInitializer 在启动时播种（密码 admin123），@Transactional 回滚保证不影响其它测试。
 */
@SpringBootTest
@Transactional
class UserAccessServiceTest {

    @Autowired UserAccessService userAccessService;
    @Autowired UserJpaRepository userRepo;
    @Autowired PasswordEncoder passwordEncoder;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext("t-default", "test-access"));
        // 模拟 filter 注入的当前用户为启动播种的 admin
        CurrentUserHolder.set(new CurrentUser("u-admin", "t-default", "admin", List.of("super_admin")));
    }

    @AfterEach
    void cleanup() {
        CurrentUserHolder.clear();
        TenantContextHolder.clear();
    }

    @Test
    void currentUserInfo_mapsFields() {
        UserInfo info = userAccessService.currentUserInfo();
        assertThat(info.userId()).isEqualTo("u-admin");
        assertThat(info.username()).isEqualTo("admin");
        assertThat(info.roles()).contains("super_admin");
        assertThat(info.homePath()).isEqualTo("/dlp-dashboard/index");
        // avatar 空串兜底
        assertThat(info.avatar()).isNotNull();
    }

    @Test
    void currentUserInfo_userNotFound_throws() {
        CurrentUserHolder.set(new CurrentUser("u-nonexistent", "t-default", "x", List.of()));
        assertThatThrownBy(() -> userAccessService.currentUserInfo())
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void currentAccessCodes_superAdmin_returnsWildcard() {
        assertThat(userAccessService.currentAccessCodes()).contains("*");
    }

    @Test
    void changePassword_wrongOldPassword_throwsAuthFailed() {
        assertThatThrownBy(() -> userAccessService.changePassword(
                new ChangePasswordRequest("wrong-old", "NewPass@2026")))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
        // hash 未变更
        UserEntity admin = userRepo.findByUsername("admin").orElseThrow();
        assertThat(passwordEncoder.matches("admin123", admin.getPasswordHash())).isTrue();
    }

    @Test
    void changePassword_weakNewPassword_rejectedByComplexity() {
        // 旧码正确但新码不满足复杂度（纯字母、短）
        assertThatThrownBy(() -> userAccessService.changePassword(
                new ChangePasswordRequest("admin123", "abc")))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void changePassword_valid_updatesHashAndVerifies() {
        String oldHash = userRepo.findByUsername("admin").orElseThrow().getPasswordHash();
        userAccessService.changePassword(new ChangePasswordRequest("admin123", "NewPass@2026"));

        UserEntity admin = userRepo.findByUsername("admin").orElseThrow();
        assertThat(admin.getPasswordHash()).isNotEqualTo(oldHash);
        // 新码可校验，旧码失效
        assertThat(passwordEncoder.matches("NewPass@2026", admin.getPasswordHash())).isTrue();
        assertThat(passwordEncoder.matches("admin123", admin.getPasswordHash())).isFalse();
    }
}
