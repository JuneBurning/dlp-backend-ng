package com.dlp.platform.common.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 加密对象存储测试（Req 17.3/17.4）：落地为密文、加解密往返、加密失败/KMS 不可用中止不落地明文。
 */
class EncryptingObjectStoreTest {

    private final InMemoryKmsClient kms = new InMemoryKmsClient();
    private final InMemoryEncryptionService encryption = new InMemoryEncryptionService(kms);
    private final EncryptingObjectStore store = new EncryptingObjectStore(encryption);

    @Test
    void putEncrypts_noPlaintextAtRest() {
        byte[] plain = "敏感证据内容".getBytes(StandardCharsets.UTF_8);
        String ref = store.put("t1", "ev1", plain);
        // 落地为密文（非明文）
        byte[] stored = store.rawCiphertext(ref);
        assertThat(stored).isNotEqualTo(plain);
        // get 解密还原明文
        assertThat(store.get(ref)).isEqualTo(plain);
    }

    @Test
    void encryptionFails_abortsNoPlaintextLanded() {
        encryption.setEncryptionFailing(true);
        byte[] plain = "secret".getBytes(StandardCharsets.UTF_8);
        // put 抛异常 → 不落地明文
        assertThatThrownBy(() -> store.put("t1", "ev1", plain))
                .isInstanceOf(IllegalStateException.class);
        encryption.setEncryptionFailing(false);
        // 无对象被存储
        assertThat(store.exists("t1/ev1")).isFalse();
        assertThat(store.rawCiphertext("t1/ev1")).isNull();
    }

    @Test
    void kmsUnavailable_rejectsPut() {
        kms.setAvailable(false);
        assertThatThrownBy(() -> store.put("t1", "ev1", "x".getBytes()))
                .isInstanceOf(IllegalStateException.class); // Req 17.6：KMS 不可用拒绝加解密
    }
}
