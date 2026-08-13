package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.api.AuthApi;
import com.dlp.platform.platformmgmt.auth.repository.MfaTokenEntity;
import com.dlp.platform.platformmgmt.auth.repository.RefreshTokenEntity;
import com.dlp.platform.platformmgmt.auth.repository.RefreshTokenJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 鉴权服务单元测试（Mockito）。覆盖登录存在性/禁用/锁定/失败计数/锁定阈值/MFA 分支，
 * MFA 验证（TOTP/恢复码）成功与失败累计，登出吊销，刷新 token 无效/失效/轮换。
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserJpaRepository userRepo;
    @Mock UserRoleJpaRepository userRoleRepo;
    @Mock RefreshTokenJpaRepository refreshRepo;
    @Mock JwtTokenService jwt;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AuditLogService auditLog;
    @Mock TotpMfaService totpMfa;
    @Mock MfaTokenService mfaTokenService;

    private AuthService service;

    @BeforeEach
    void setup() {
        service = new AuthService(userRepo, userRoleRepo, refreshRepo, jwt,
                passwordEncoder, auditLog, totpMfa, mfaTokenService);
    }

    private UserEntity activeUser(String username) {
        UserEntity u = new UserEntity();
        u.setId("u-" + username);
        u.setTenantId("t-default");
        u.setUsername(username);
        u.setPasswordHash("$2a$10$hashedvalue");
        u.setStatus("active");
        u.setLoginFailCount(0);
        u.setLockedUntil(null);
        u.setMfaEnabled(false);
        return u;
    }

    private void stubIssueTokens() {
        when(jwt.accessTokenTtlSeconds()).thenReturn(3600L);
        when(jwt.refreshTokenTtlSeconds()).thenReturn(86400L);
        when(jwt.issueAccessToken(anyString(), anyString(), anyString(), anyList())).thenReturn("access-token");
        when(jwt.issueRefreshTokenValue()).thenReturn("refresh-value");
        when(jwt.hashRefreshToken("refresh-value")).thenReturn("refresh-hash");
    }

    // --- login ---

    @Test
    void login_userNotFound_throwsAuthFailed_noSave() {
        when(userRepo.findByUsername("ghost")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.login(new AuthApi.LoginRequest("ghost", "pw"), "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
        verify(userRepo, never()).save(any());
    }

    @Test
    void login_disabled_throwsAuthFailed() {
        UserEntity u = activeUser("bob");
        u.setStatus("disabled");
        when(userRepo.findByUsername("bob")).thenReturn(Optional.of(u));
        assertThatThrownBy(() -> service.login(new AuthApi.LoginRequest("bob", "pw"), "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void login_locked_throwsAuthFailed() {
        UserEntity u = activeUser("bob");
        u.setStatus("locked");
        u.setLockedUntil(Instant.now().plusSeconds(200));
        when(userRepo.findByUsername("bob")).thenReturn(Optional.of(u));
        assertThatThrownBy(() -> service.login(new AuthApi.LoginRequest("bob", "pw"), "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void login_wrongPassword_incrementsFailCount_noLockBelowThreshold() {
        UserEntity u = activeUser("bob");
        when(userRepo.findByUsername("bob")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("bad", "$2a$10$hashedvalue")).thenReturn(false);
        assertThatThrownBy(() -> service.login(new AuthApi.LoginRequest("bob", "bad"), "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class);
        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepo).save(captor.capture());
        assertThat(captor.getValue().getLoginFailCount()).isEqualTo(1);
        assertThat(captor.getValue().getLockedUntil()).isNull();
        assertThat(captor.getValue().getStatus()).isEqualTo("active");
    }

    @Test
    void login_fifthFailure_locksAccount() {
        UserEntity u = activeUser("bob");
        u.setLoginFailCount(4);
        when(userRepo.findByUsername("bob")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("bad", "$2a$10$hashedvalue")).thenReturn(false);
        assertThatThrownBy(() -> service.login(new AuthApi.LoginRequest("bob", "bad"), "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class);
        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepo).save(captor.capture());
        assertThat(captor.getValue().getLoginFailCount()).isEqualTo(5);
        assertThat(captor.getValue().getLockedUntil()).isNotNull();
        assertThat(captor.getValue().getStatus()).isEqualTo("locked");
    }

    @Test
    void login_mfaEnrolled_returnsMfaPending_noAccessToken() {
        UserEntity u = activeUser("alice");
        when(userRepo.findByUsername("alice")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("pw", "$2a$10$hashedvalue")).thenReturn(true);
        when(totpMfa.isUserEnrolled(u)).thenReturn(true);
        when(mfaTokenService.issue(u)).thenReturn("mfa-token");
        when(jwt.accessTokenTtlSeconds()).thenReturn(3600L);
        when(jwt.refreshTokenTtlSeconds()).thenReturn(86400L);

        AuthApi.LoginResult out = service.login(new AuthApi.LoginRequest("alice", "pw"), "1.1.1.1", "ua");
        assertThat(out.mfaRequired()).isTrue();
        assertThat(out.mfaToken()).isEqualTo("mfa-token");
        assertThat(out.accessToken()).isNull();
        assertThat(out.refreshToken()).isNull();
        verify(jwt, never()).issueAccessToken(any(), any(), any(), any());
    }

    @Test
    void login_normal_success_issuesTokens() {
        UserEntity u = activeUser("alice");
        when(userRepo.findByUsername("alice")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches("pw", "$2a$10$hashedvalue")).thenReturn(true);
        when(totpMfa.isUserEnrolled(u)).thenReturn(false);
        when(userRoleRepo.findByUserIdAndTenantId("u-alice", "t-default")).thenReturn(List.of());
        stubIssueTokens();

        AuthApi.LoginResult out = service.login(new AuthApi.LoginRequest("alice", "pw"), "1.1.1.1", "ua");
        assertThat(out.accessToken()).isEqualTo("access-token");
        assertThat(out.refreshToken()).isEqualTo("refresh-value");
        verify(refreshRepo).save(argThat(e -> "refresh-hash".equals(e.getTokenHash()) && !e.isRevoked()));
    }

    // --- verifyMfa ---

    @Test
    void verifyMfa_correctCode_consumesTokenAndIssuesTokens() {
        MfaTokenEntity token = tokenEntity("u-alice");
        when(mfaTokenService.findValid("mfa-token")).thenReturn(token);
        UserEntity u = activeUser("alice");
        when(userRepo.findById("u-alice")).thenReturn(Optional.of(u));
        when(totpMfa.verifyCode(u, "123456")).thenReturn(true);
        when(userRoleRepo.findByUserIdAndTenantId("u-alice", "t-default")).thenReturn(List.of());
        stubIssueTokens();

        AuthApi.LoginResult out = service.verifyMfa("mfa-token", "123456", "1.1.1.1", "ua");
        assertThat(out.accessToken()).isEqualTo("access-token");
        verify(mfaTokenService).markConsumed(token);
    }

    @Test
    void verifyMfa_wrongCode_recordsFailureAndThrows() {
        MfaTokenEntity token = tokenEntity("u-alice");
        when(mfaTokenService.findValid("mfa-token")).thenReturn(token);
        UserEntity u = activeUser("alice");
        when(userRepo.findById("u-alice")).thenReturn(Optional.of(u));
        when(totpMfa.verifyCode(u, "000000")).thenReturn(false);
        when(mfaTokenService.recordFailure(token)).thenReturn(1);

        assertThatThrownBy(() -> service.verifyMfa("mfa-token", "000000", "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
        verify(mfaTokenService, never()).markConsumed(any());
    }

    // --- logout ---

    @Test
    void logout_revokesRefreshToken() {
        RefreshTokenEntity rt = new RefreshTokenEntity();
        rt.setRevoked(false);
        rt.setTokenHash("hash");
        when(jwt.hashRefreshToken("rt")).thenReturn("hash");
        when(refreshRepo.findByTokenHash("hash")).thenReturn(Optional.of(rt));

        service.logout("rt");
        assertThat(rt.isRevoked()).isTrue();
        verify(refreshRepo).save(rt);
    }

    @Test
    void logout_tokenNotFound_noop() {
        when(jwt.hashRefreshToken("rt")).thenReturn("hash");
        when(refreshRepo.findByTokenHash("hash")).thenReturn(Optional.empty());
        service.logout("rt");
        verify(refreshRepo, never()).save(any());
    }

    // --- refresh ---

    @Test
    void refresh_tokenNotFound_throwsAuthFailed() {
        when(jwt.hashRefreshToken("rt")).thenReturn("hash");
        when(refreshRepo.findByTokenHash("hash")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.refresh("rt", "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
    }

    @Test
    void refresh_expired_throwsAuthFailed() {
        RefreshTokenEntity rt = refreshTokenEntity("u-alice", false, Instant.now().minusSeconds(60));
        when(jwt.hashRefreshToken("rt")).thenReturn("hash");
        when(refreshRepo.findByTokenHash("hash")).thenReturn(Optional.of(rt));
        assertThatThrownBy(() -> service.refresh("rt", "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
    }

    @Test
    void refresh_revoked_throwsAuthFailed() {
        RefreshTokenEntity rt = refreshTokenEntity("u-alice", true, Instant.now().plusSeconds(60));
        when(jwt.hashRefreshToken("rt")).thenReturn("hash");
        when(refreshRepo.findByTokenHash("hash")).thenReturn(Optional.of(rt));
        assertThatThrownBy(() -> service.refresh("rt", "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
    }

    @Test
    void refresh_valid_revokesOldAndIssuesNew() {
        RefreshTokenEntity rt = refreshTokenEntity("u-alice", false, Instant.now().plusSeconds(60));
        when(jwt.hashRefreshToken("rt")).thenReturn("hash");
        when(refreshRepo.findByTokenHash("hash")).thenReturn(Optional.of(rt));
        UserEntity u = activeUser("alice");
        when(userRepo.findById("u-alice")).thenReturn(Optional.of(u));
        when(userRoleRepo.findByUserIdAndTenantId("u-alice", "t-default")).thenReturn(List.of());
        stubIssueTokens();

        AuthApi.LoginResult out = service.refresh("rt", "1.1.1.1", "ua");
        assertThat(out.accessToken()).isEqualTo("access-token");
        // 旧 token 被吊销
        assertThat(rt.isRevoked()).isTrue();
        verify(refreshRepo).save(rt);
        // 签发并持久化新 refresh
        verify(refreshRepo).save(argThat(e -> "refresh-hash".equals(e.getTokenHash())));
    }

    private MfaTokenEntity tokenEntity(String userId) {
        MfaTokenEntity t = new MfaTokenEntity();
        t.setId("mt-1");
        t.setUserId(userId);
        t.setTenantId("t-default");
        t.setConsumed(false);
        t.setFailures(0);
        t.setExpiresAt(Instant.now().plusSeconds(300));
        return t;
    }

    private RefreshTokenEntity refreshTokenEntity(String userId, boolean revoked, Instant expiresAt) {
        RefreshTokenEntity rt = new RefreshTokenEntity();
        rt.setId("rt-1");
        rt.setUserId(userId);
        rt.setTenantId("t-default");
        rt.setTokenHash("hash");
        rt.setRevoked(revoked);
        rt.setExpiresAt(expiresAt);
        return rt;
    }
}
