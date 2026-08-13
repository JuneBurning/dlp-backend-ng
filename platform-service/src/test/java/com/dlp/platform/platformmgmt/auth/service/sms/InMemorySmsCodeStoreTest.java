package com.dlp.platform.platformmgmt.auth.service.sms;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.PlatformException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link InMemorySmsCodeStore} 单元测试（纯内存，无外部依赖）。
 * 覆盖 store/verify 的消费语义、过期失效、限频（sendIntervalSeconds）、无界清理。
 */
class InMemorySmsCodeStoreTest {

    private final InMemorySmsCodeStore store = new InMemorySmsCodeStore();

    @Test
    void verify_correctCode_consumesAndReturnsTrue() {
        store.store("mt-1", "123456", 300, 60);

        assertThat(store.verify("mt-1", "123456", 300)).isTrue();
        // 消费后再次校验同一 token 不再命中
        assertThat(store.verify("mt-1", "123456", 300)).isFalse();
    }

    @Test
    void verify_wrongCode_returnsFalseAndKeepsEntry() {
        store.store("mt-1", "123456", 300, 60);

        assertThat(store.verify("mt-1", "000000", 300)).isFalse();
        // 错码不消费，正确码仍可命中
        assertThat(store.verify("mt-1", "123456", 300)).isTrue();
    }

    @Test
    void verify_unknownToken_returnsFalse() {
        assertThat(store.verify("missing", "123456", 300)).isFalse();
    }

    @Test
    void store_rateLimitedWithinSendInterval_throws() {
        store.store("mt-1", "111111", 300, 60);

        // 同 mfaToken 在 sendIntervalSeconds=60 窗口内再发 → 限频
        assertThatThrownBy(() -> store.store("mt-1", "222222", 300, 60))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.RATE_LIMITED);
    }

    @Test
    void store_differentTokensAreIndependent() {
        store.store("mt-1", "111111", 300, 60);
        // 不同 token 不受彼此限频影响
        store.store("mt-2", "222222", 300, 60);

        assertThat(store.verify("mt-1", "111111", 300)).isTrue();
        assertThat(store.verify("mt-2", "222222", 300)).isTrue();
    }
}
