package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.repository.MfaTokenEntity;
import com.dlp.platform.platformmgmt.auth.repository.MfaTokenJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.config.PlatformProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * MFA 待挑战令牌服务（镜像 refresh-token 的 DB 哈希存储模式，无 Redis 依赖）。
 * /login 命中 MFA 时 {@link #issue(UserEntity)} 签发一次性 mfaToken（原文返前端、SHA-256 哈希入库），
 * /mfa/verify 消费：失败累计 failures，达 {@code mfa-max-failures} 锁定 {@code mfa-lock-seconds}。
 */
@Service
public class MfaTokenService {

    private final MfaTokenJpaRepository tokenRepo;
    private final JwtTokenService jwt;
    private final AuthProperties authProps;
    private final PlatformProperties platformProps;

    public MfaTokenService(MfaTokenJpaRepository tokenRepo, JwtTokenService jwt,
                           AuthProperties authProps, PlatformProperties platformProps) {
        this.tokenRepo = tokenRepo;
        this.jwt = jwt;
        this.authProps = authProps;
        this.platformProps = platformProps;
    }

    /** 签发 mfaToken 原文（DB 存其 SHA-256 哈希），TTL = dlp.auth.mfa.token-ttl-seconds。 */
    @Transactional
    public String issue(UserEntity user) {
        String raw = jwt.issueRefreshTokenValue();
        MfaTokenEntity e = new MfaTokenEntity();
        e.setId(UUID.randomUUID().toString());
        e.setUserId(user.getId());
        e.setTenantId(user.getTenantId());
        e.setTokenHash(jwt.hashRefreshToken(raw));
        e.setExpiresAt(Instant.now().plusSeconds(authProps.mfa().tokenTtlSeconds()));
        e.setConsumed(false);
        e.setFailures(0);
        e.setLockedUntil(null);
        e.setCreatedAt(Instant.now());
        tokenRepo.save(e);
        return raw;
    }

    /** 按 mfaToken 原文查找有效令牌：不存在/已消费/已过期/已锁定 抛 AUTH_FAILED。 */
    @Transactional
    public MfaTokenEntity findValid(String mfaToken) {
        if (mfaToken == null || mfaToken.isBlank()) {
            throw new PlatformException(ErrorCode.AUTH_FAILED, "mfaToken 缺失");
        }
        MfaTokenEntity e = tokenRepo.findByTokenHash(jwt.hashRefreshToken(mfaToken))
                .orElseThrow(() -> new PlatformException(ErrorCode.AUTH_FAILED, "mfaToken 无效"));
        Instant now = Instant.now();
        if (e.isConsumed()) {
            throw new PlatformException(ErrorCode.AUTH_FAILED, "mfaToken 已使用，请重新登录");
        }
        if (e.getExpiresAt().isBefore(now)) {
            throw new PlatformException(ErrorCode.AUTH_FAILED, "mfaToken 已过期，请重新登录");
        }
        if (e.getLockedUntil() != null && e.getLockedUntil().isAfter(now)) {
            throw new PlatformException(ErrorCode.AUTH_FAILED, "连续失败次数过多，请 " + platformProps.mfaLockSeconds() + " 秒后重试");
        }
        return e;
    }

    /** 记录一次失败：failures+1，达上限锁定。 */
    @Transactional
    public int recordFailure(MfaTokenEntity e) {
        int fails = e.getFailures() + 1;
        e.setFailures(fails);
        if (fails >= platformProps.mfaMaxFailures()) {
            e.setLockedUntil(Instant.now().plusSeconds(platformProps.mfaLockSeconds()));
        }
        tokenRepo.save(e);
        return fails;
    }

    /** 标记已消费（验证通过后）。 */
    @Transactional
    public void markConsumed(MfaTokenEntity e) {
        e.setConsumed(true);
        tokenRepo.save(e);
    }
}
