package com.dlp.platform.common.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 加密与密钥管理单元测试（Req 17.4/17.6）。
 */
class EncryptionServiceTest {

    private final InMemoryKmsClient kms = new InMemoryKmsClient();
    private final InMemoryEncryptionService encryption = new InMemoryEncryptionService(kms);

    @Test
    void encryptDecrypt_roundTrips() {
        byte[] plain = "敏感数据".getBytes(StandardCharsets.UTF_8);
        byte[] cipher = encryption.encrypt("t1", plain);
        assertThat(cipher).isNotEqualTo(plain); // 已加密（非明文落地）
        byte[] recovered = encryption.decrypt("t1", cipher);
        assertThat(recovered).isEqualTo(plain);
    }

    @Test
    void kmsUnavailable_rejectsEncryption() {
        kms.setAvailable(false);
        assertThatThrownBy(() -> encryption.encrypt("t1", "x".getBytes()))
                .isInstanceOf(IllegalStateException.class); // Req 17.6：KMS 不可用拒绝加解密
    }

    @Test
    void encryptionFails_abortsNoPlaintextLanded() {
        encryption.setEncryptionFailing(true);
        assertThatThrownBy(() -> encryption.encrypt("t1", "secret".getBytes()))
                .isInstanceOf(IllegalStateException.class); // Req 17.4：加密失败中止，不落地明文
    }

    @Test
    void kmsUnavailable_disabled() {
        kms.setAvailable(false);
        assertThat(encryption.enabled()).isFalse();
    }

    @Test
    void encryptNullPlaintextReturnsEmpty() {
        // xor(null, key) → new byte[0]（不落地明文、不抛 NPE）
        assertThat(encryption.encrypt("t1", null)).isEmpty();
    }

    @Test
    void encryptEmptyPlaintextReturnsEmpty() {
        assertThat(encryption.encrypt("t1", new byte[0])).isEmpty();
    }

    @Test
    void decryptNullAndEmptyRoundTrips() {
        assertThat(encryption.decrypt("t1", null)).isEmpty();
        byte[] emptyCipher = encryption.encrypt("t1", new byte[0]);
        assertThat(encryption.decrypt("t1", emptyCipher)).isEmpty();
    }

    @Test
    void encryptIsDeterministicPerTenantDueToStaticDek() {
        // InMemoryKmsClient.dataKey 按 tenantId 派生确定 DEK → XOR 确定性：相同明文产生相同密文
        byte[] plain = "敏感数据".getBytes(StandardCharsets.UTF_8);
        byte[] cipher1 = encryption.encrypt("t1", plain);
        byte[] cipher2 = encryption.encrypt("t1", plain);
        assertThat(cipher1).isEqualTo(cipher2);
    }

    @Test
    void differentTenantsProduceDifferentCiphertexts() {
        // 不同 tenantId → 不同 DEK → 不同密文
        byte[] plain = "敏感数据".getBytes(StandardCharsets.UTF_8);
        byte[] c1 = encryption.encrypt("t1", plain);
        byte[] c2 = encryption.encrypt("t2", plain);
        assertThat(c1).isNotEqualTo(c2);
        // 各自可独立解密回原文
        assertThat(encryption.decrypt("t1", c1)).isEqualTo(plain);
        assertThat(encryption.decrypt("t2", c2)).isEqualTo(plain);
    }

    @Test
    void decryptFailingThrows() {
        encryption.setEncryptionFailing(true);
        assertThatThrownBy(() -> encryption.decrypt("t1", new byte[]{1, 2, 3}))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void enabledReflectsKmsAvailability() {
        assertThat(encryption.enabled()).isTrue();
        kms.setAvailable(false);
        assertThat(encryption.enabled()).isFalse();
        kms.setAvailable(true);
        assertThat(encryption.enabled()).isTrue();
    }
}
