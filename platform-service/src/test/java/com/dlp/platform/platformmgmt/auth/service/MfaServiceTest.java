package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.platformmgmt.auth.api.MfaApi.MfaResult;
import com.dlp.platform.platformmgmt.auth.repository.MfaSessionEntity;
import com.dlp.platform.platformmgmt.auth.repository.MfaSessionJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * MFA 服务测试（迁移自旧 PlatformServiceTest.verifyMfa 用例，Req 12.5/12.6/12.7）。
 * 300s 有效；错误/过期失败计数+1；连续 5 次锁定 300s。
 */
@SpringBootTest
@Transactional
class MfaServiceTest {

    @Autowired
    MfaService mfaService;
    @Autowired
    MfaSessionJpaRepository mfaRepo;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext("t-default", "test-req"));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @Test
    void verifyMfa_correctCodeWithinValidity_succeeds() {
        MfaSessionEntity session = mfaService.issueMfa("u-mfa-ok");
        MfaResult result = mfaService.verifyMfa("u-mfa-ok", session.getCode());
        assertThat(result.success()).isTrue();
        assertThat(result.failureCount()).isZero();
    }

    @Test
    void verifyMfa_wrongCode_incrementsFailure() {
        mfaService.issueMfa("u-mfa-wrong");
        MfaResult result = mfaService.verifyMfa("u-mfa-wrong", "wrong");
        assertThat(result.success()).isFalse();
        assertThat(result.failureCount()).isEqualTo(1);
    }

    @Test
    void verifyMfa_expiredCode_fails() {
        putSession("u-mfa-expired", "123456", Instant.now().minusSeconds(400), 0, null);
        MfaResult result = mfaService.verifyMfa("u-mfa-expired", "123456");
        assertThat(result.success()).isFalse();
        assertThat(result.failureCount()).isEqualTo(1);
    }

    @Test
    void verifyMfa_fiveFailures_locks() {
        putSession("u-mfa-lock", "123456", Instant.now(), 0, null);
        for (int i = 1; i <= 5; i++) {
            mfaService.verifyMfa("u-mfa-lock", "wrong");
        }
        // 第 6 次：正确码但已锁定
        MfaResult locked = mfaService.verifyMfa("u-mfa-lock", "123456");
        assertThat(locked.success()).isFalse();
        assertThat(locked.reason()).contains("锁定");
    }

    @Test
    void verifyMfa_sessionNotFound_rejected() {
        assertThatThrownBy(() -> mfaService.verifyMfa("missing-user", "123456"))
                .isInstanceOf(NotFoundException.class);
    }

    /**
     * A3 回归：generateCode 经 issueMfa 间接产出，须为 6 位十进制数字串，
     * 且无单值占比畸高（旧 UUID.hashCode 实现会使 1xxxxx 区段概率约为其它 16 倍）。
     */
    @Test
    void issueMfa_generatedCode_isSixDigitsAndNotHeavilyBiased() {
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        int n = 200;
        for (int i = 0; i < n; i++) {
            String code = mfaService.issueMfa("u-mfa-code-" + i).getCode();
            assertThat(code).hasSize(6).matches("\\d{6}");
            counts.merge(code, 1, Integer::sum);
        }
        // 200 次抽样中单值不应超过 5 次（旧偏置实现下 1xxxxx 区段可远超此阈值）
        int maxCount = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        assertThat(maxCount).isLessThanOrEqualTo(5);
    }

    private void putSession(String userId, String code, Instant issuedAt, int failures, Instant lockedUntil) {
        MfaSessionEntity s = new MfaSessionEntity();
        s.setId(UUID.randomUUID().toString());
        s.setTenantId("t-default");
        s.setUserId(userId);
        s.setCode(code);
        s.setIssuedAt(issuedAt);
        s.setFailures(failures);
        s.setLockedUntil(lockedUntil);
        mfaRepo.save(s);
    }
}
