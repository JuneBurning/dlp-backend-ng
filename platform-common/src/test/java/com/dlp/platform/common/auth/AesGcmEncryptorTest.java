package com.dlp.platform.common.auth;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** AesGcmEncryptor 往返 + TotpService 密钥生成/校验一致性单元测试。 */
class AesGcmEncryptorTest {

    private final AesGcmEncryptor aes = new AesGcmEncryptor("dlp-mfa-secret-change-me-please-32bytes");
    private final TotpService totp = new TotpService();

    @Test
    void encryptDecrypt_roundTrips() {
        String secret = totp.generateSecret();
        String encrypted = aes.encrypt(secret);
        assertThat(encrypted).isNotEqualTo(secret);
        assertThat(aes.decrypt(encrypted)).isEqualTo(secret);
    }

    @Test
    void currentCode_matchesVerifyCode_sameSecret() {
        String secret = totp.generateSecret();
        String code = totp.currentCode(secret);
        // currentCode 用原始 secret 生成；verifyCode 也用原始 secret 校验
        assertThat(totp.verifyCode(secret, code)).isTrue();
    }

    @Test
    void currentCode_matchesVerifyCode_afterEncryptDecryptRoundTrip() {
        // 模拟 TotpMfaService.verifyCode 的路径：从 DB 取加密密钥→解密→校验
        String secret = totp.generateSecret();
        String storedEncrypted = aes.encrypt(secret);
        String recoveredSecret = aes.decrypt(storedEncrypted);
        String code = totp.currentCode(secret);  // 前端/TOTP app 用原始 secret 生成
        assertThat(totp.verifyCode(recoveredSecret, code))
                .as("解密后的密钥必须能校验由原始密钥生成的码").isTrue();
    }
}
