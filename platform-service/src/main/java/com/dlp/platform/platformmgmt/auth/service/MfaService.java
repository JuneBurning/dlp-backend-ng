package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.platformmgmt.auth.api.MfaApi.MfaResult;
import com.dlp.platform.platformmgmt.auth.repository.MfaSessionEntity;
import com.dlp.platform.platformmgmt.auth.repository.MfaSessionJpaRepository;
import com.dlp.platform.platformmgmt.config.PlatformProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

/**
 * MFA 服务（Req 12.5/12.6/12.7）。由旧 platformmgmt.service.PlatformService 的内存 MFA 迁移至 JPA：
 * 6 位验证码 + 有效期 300s + 连续失败 5 次锁定 300s，落 platform_mfa_sessions。
 */
@Service
public class MfaService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final MfaSessionJpaRepository mfaRepo;
    private final PlatformProperties props;

    public MfaService(MfaSessionJpaRepository mfaRepo, PlatformProperties props) {
        this.mfaRepo = mfaRepo;
        this.props = props;
    }

    /** 签发 MFA 会话（生成 6 位验证码 + issuedAt）。每用户至多一个有效会话。 */
    @Transactional
    public MfaSessionEntity issueMfa(String userId) {
        String tenantId = TenantContextHolder.requireTenantId();
        mfaRepo.deleteByTenantIdAndUserId(tenantId, userId);
        mfaRepo.flush();
        MfaSessionEntity s = new MfaSessionEntity();
        s.setId(UUID.randomUUID().toString());
        s.setTenantId(tenantId);
        s.setUserId(userId);
        s.setCode(generateCode());
        s.setIssuedAt(Instant.now());
        s.setFailures(0);
        s.setLockedUntil(null);
        return mfaRepo.save(s);
    }

    /**
     * MFA 校验（Req 12.5/12.6/12.7）：
     * 锁定期内直接失败；码正确且未过期→成功并重置计数；否则失败计数+1，达上限锁定。
     */
    @Transactional
    public MfaResult verifyMfa(String userId, String code) {
        String tenantId = TenantContextHolder.requireTenantId();
        MfaSessionEntity session = mfaRepo.findByTenantIdAndUserId(tenantId, userId)
                .orElseThrow(() -> new NotFoundException("MFA 会话不存在：" + userId));
        Instant now = Instant.now();

        if (session.getLockedUntil() != null && now.isBefore(session.getLockedUntil())) {
            return new MfaResult(userId, false, "MFA 已锁定，请稍后重试", session.getFailures());
        }

        boolean codeValid = code.equals(session.getCode());
        boolean notExpired = !now.isAfter(session.getIssuedAt().plusSeconds(props.mfaValiditySeconds()));
        if (codeValid && notExpired) {
            session.setFailures(0);
            session.setLockedUntil(null);
            mfaRepo.save(session);
            return new MfaResult(userId, true, "认证成功", 0);
        }

        int failures = session.getFailures() + 1;
        Instant lockedUntil = failures >= props.mfaMaxFailures() ? now.plusSeconds(props.mfaLockSeconds()) : null;
        session.setFailures(failures);
        session.setLockedUntil(lockedUntil);
        mfaRepo.save(session);
        String reason = !codeValid ? "验证码错误" : "验证码已过期";
        if (lockedUntil != null) {
            reason = "连续失败达上限，MFA 已锁定 " + props.mfaLockSeconds() + " 秒";
        }
        return new MfaResult(userId, false, reason, failures);
    }

    private String generateCode() {
        // SecureRandom 逐位生成 6 位十进制码，等概率覆盖 000000–999999。
        // 旧实现 UUID.hashCode()&0xFFFFFF 再 substring(0,6) 使 1xxxxx 区段概率约为其它码的 16 倍，已废弃。
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }
}
