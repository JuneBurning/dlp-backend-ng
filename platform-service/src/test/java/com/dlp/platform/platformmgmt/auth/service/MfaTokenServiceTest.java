package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.repository.MfaTokenEntity;
import com.dlp.platform.platformmgmt.auth.repository.MfaTokenJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.config.PlatformProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * MFA 待挑战令牌服务单元测试。覆盖签发（原文返/哈希入库/TTL）、查找有效性各项拒绝路径、
 * 失败累计与锁定阈值、消费标记。
 */
@ExtendWith(MockitoExtension.class)
class MfaTokenServiceTest {

    @Mock MfaTokenJpaRepository tokenRepo;
    @Mock JwtTokenService jwt;

    private AuthProperties authProps;
    private PlatformProperties platformProps;
    private MfaTokenService service;

    @BeforeEach
    void setup() {
        // mfa.tokenTtlSeconds=300
        authProps = new AuthProperties("dlp-platform-secret-change-me-please-32bytes", 3600, 86400, null,
                new AuthProperties.Mfa("DLP", 300L, "dlp-mfa-secret-change-me-please-32bytes"), null, null);
        platformProps = new PlatformProperties(300, 5, 300, null);
        service = new MfaTokenService(tokenRepo, jwt, authProps, platformProps);
    }

    @Test
    void issue_storesHashNotRaw_andReturnsRaw() {
        when(jwt.issueRefreshTokenValue()).thenReturn("raw-token");
        when(jwt.hashRefreshToken("raw-token")).thenReturn("hash-token");

        UserEntity u = new UserEntity();
        u.setId("u-alice");
        u.setTenantId("t-default");

        String raw = service.issue(u);
        assertThat(raw).isEqualTo("raw-token");

        ArgumentCaptor<MfaTokenEntity> captor = ArgumentCaptor.forClass(MfaTokenEntity.class);
        verify(tokenRepo).save(captor.capture());
        MfaTokenEntity saved = captor.getValue();
        assertThat(saved.getTokenHash()).isEqualTo("hash-token");
        assertThat(saved.getUserId()).isEqualTo("u-alice");
        assertThat(saved.getTenantId()).isEqualTo("t-default");
        assertThat(saved.isConsumed()).isFalse();
        assertThat(saved.getFailures()).isZero();
        assertThat(saved.getExpiresAt()).isAfter(Instant.now());
    }

    @Test
    void findValid_blankToken_throws() {
        assertThatThrownBy(() -> service.findValid(""))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
        verify(tokenRepo, never()).findByTokenHash(any());
    }

    @Test
    void findValid_notFound_throws() {
        when(jwt.hashRefreshToken("x")).thenReturn("h");
        when(tokenRepo.findByTokenHash("h")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.findValid("x"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
    }

    @Test
    void findValid_consumed_throws() {
        when(jwt.hashRefreshToken("x")).thenReturn("h");
        MfaTokenEntity e = entity("h", true, 0, Instant.now().plusSeconds(60), null);
        when(tokenRepo.findByTokenHash("h")).thenReturn(Optional.of(e));
        assertThatThrownBy(() -> service.findValid("x"))
                .isInstanceOf(PlatformException.class)
                .matches(ex -> ((PlatformException) ex).getErrorCode() == ErrorCode.AUTH_FAILED);
    }

    @Test
    void findValid_expired_throws() {
        when(jwt.hashRefreshToken("x")).thenReturn("h");
        MfaTokenEntity e = entity("h", false, 0, Instant.now().minusSeconds(1), null);
        when(tokenRepo.findByTokenHash("h")).thenReturn(Optional.of(e));
        assertThatThrownBy(() -> service.findValid("x"))
                .isInstanceOf(PlatformException.class)
                .matches(ex -> ((PlatformException) ex).getErrorCode() == ErrorCode.AUTH_FAILED);
    }

    @Test
    void findValid_locked_throws() {
        when(jwt.hashRefreshToken("x")).thenReturn("h");
        MfaTokenEntity e = entity("h", false, 3, Instant.now().plusSeconds(60), Instant.now().plusSeconds(200));
        when(tokenRepo.findByTokenHash("h")).thenReturn(Optional.of(e));
        assertThatThrownBy(() -> service.findValid("x"))
                .isInstanceOf(PlatformException.class)
                .matches(ex -> ((PlatformException) ex).getErrorCode() == ErrorCode.AUTH_FAILED);
    }

    @Test
    void findValid_valid_returnsEntity() {
        when(jwt.hashRefreshToken("x")).thenReturn("h");
        MfaTokenEntity e = entity("h", false, 0, Instant.now().plusSeconds(60), null);
        when(tokenRepo.findByTokenHash("h")).thenReturn(Optional.of(e));
        assertThat(service.findValid("x")).isSameAs(e);
    }

    @Test
    void recordFailure_belowThreshold_incrementsOnly() {
        MfaTokenEntity e = entity("h", false, 2, Instant.now().plusSeconds(60), null);
        int fails = service.recordFailure(e);
        assertThat(fails).isEqualTo(3);
        assertThat(e.getFailures()).isEqualTo(3);
        assertThat(e.getLockedUntil()).isNull();
        verify(tokenRepo).save(e);
    }

    @Test
    void recordFailure_atThreshold_locks() {
        MfaTokenEntity e = entity("h", false, 4, Instant.now().plusSeconds(60), null);
        int fails = service.recordFailure(e);
        assertThat(fails).isEqualTo(5);
        assertThat(e.getLockedUntil()).isNotNull();
        verify(tokenRepo).save(e);
    }

    @Test
    void markConsumed_setsConsumed() {
        MfaTokenEntity e = entity("h", false, 0, Instant.now().plusSeconds(60), null);
        service.markConsumed(e);
        assertThat(e.isConsumed()).isTrue();
        verify(tokenRepo).save(e);
    }

    private MfaTokenEntity entity(String hash, boolean consumed, int failures, Instant expiresAt, Instant lockedUntil) {
        MfaTokenEntity e = new MfaTokenEntity();
        e.setId("mt-1");
        e.setUserId("u-alice");
        e.setTenantId("t-default");
        e.setTokenHash(hash);
        e.setConsumed(consumed);
        e.setFailures(failures);
        e.setExpiresAt(expiresAt);
        e.setLockedUntil(lockedUntil);
        e.setCreatedAt(Instant.now());
        return e;
    }
}
