package com.dlp.platform.common.security;

import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.api.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * TLS 策略校验测试（Req 17.1/17.2）。
 */
class TlsPolicyCheckerTest {

    private final TlsPolicyChecker checker = new TlsPolicyChecker("TLSv1.2");

    @Test
    void compliantVersions_allowed() {
        assertThat(checker.isCompliant("TLSv1.2")).isTrue();
        assertThat(checker.isCompliant("TLSv1.3")).isTrue();
        checker.requireTls("TLSv1.2"); // 不抛
        checker.requireTls("TLSv1.3");
    }

    @Test
    void downgradeRejected() {
        // 低于 1.2 → 拒绝（Req 17.2）
        assertThatThrownBy(() -> checker.requireTls("TLSv1.0"))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.TRANSPORT_SECURITY);
        assertThatThrownBy(() -> checker.requireTls("TLSv1.1"))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(checker.isCompliant("TLSv1.1")).isFalse();
    }

    @Test
    void handshakeFailure_rejected() {
        // null/空/非法（握手失败）→ 拒绝
        assertThatThrownBy(() -> checker.requireTls(null)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> checker.requireTls("")).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> checker.requireTls("  ")).isInstanceOf(BusinessRuleException.class);
        assertThat(checker.isCompliant(null)).isFalse();
    }
}
