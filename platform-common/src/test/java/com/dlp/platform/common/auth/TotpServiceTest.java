package com.dlp.platform.common.auth;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link TotpService} 单元测试（RFC 6238）：密钥生成（非空/纯 Base32）/当前码 6 位/校验通过当前码与拒绝错误码/
 * otpauth URI。
 */
class TotpServiceTest {

    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    @Test
    void generateSecretIsNonBlankAndBase32NoPadding() {
        TotpService totp = new TotpService();
        String secret = totp.generateSecret();
        assertThat(secret).isNotBlank();
        // 20 字节 → Base32 编码 32 字符（去填充 '=' 后无 = 号）
        assertThat(secret).doesNotContain("=");
        // 全部字符属于 Base32 字母表（A-Z, 2-7）
        for (char c : secret.toCharArray()) {
            assertThat(BASE32_ALPHABET.indexOf(c)).as("invalid base32 char: %c", c).isGreaterThanOrEqualTo(0);
        }
    }

    @Test
    void generateSecretEachCallProducesFreshSecret() {
        TotpService totp = new TotpService();
        String s1 = totp.generateSecret();
        String s2 = totp.generateSecret();
        // 极高概率不同（20 字节随机）
        assertThat(s1).isNotEqualTo(s2);
    }

    @Test
    void currentCodeIsSixDigits() {
        TotpService totp = new TotpService();
        String secret = totp.generateSecret();
        String code = totp.currentCode(secret);
        assertThat(code).hasSize(6);
        assertThat(code).matches("\\d{6}");
    }

    @Test
    void currentCodeBlankSecretThrows() {
        TotpService totp = new TotpService();
        assertThatThrownBy(() -> totp.currentCode(" "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> totp.currentCode(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void verifyCodeAcceptsCurrentCode() {
        TotpService totp = new TotpService();
        String secret = totp.generateSecret();
        String code = totp.currentCode(secret);
        assertThat(totp.verifyCode(secret, code)).isTrue();
    }

    @Test
    void verifyCodeRejectsWrongCode() {
        TotpService totp = new TotpService();
        String secret = totp.generateSecret();
        // 构造一个 6 位但几乎肯定错误的码（与当前码不同的概率极高）
        String code = totp.currentCode(secret);
        String wrong = code.equals("000000") ? "111111" : "000000";
        assertThat(totp.verifyCode(secret, wrong)).isFalse();
    }

    @Test
    void verifyCodeRejectsMalformedCode() {
        TotpService totp = new TotpService();
        String secret = totp.generateSecret();
        // 长度不为 6 → false
        assertThat(totp.verifyCode(secret, "12345")).isFalse();
        assertThat(totp.verifyCode(secret, "1234567")).isFalse();
        // 包含非数字 → false（长度 6 但非全数字）
        assertThat(totp.verifyCode(secret, "abc123")).isFalse();
    }

    @Test
    void verifyCodeRejectsBlankSecret() {
        TotpService totp = new TotpService();
        assertThat(totp.verifyCode("", "123456")).isFalse();
        assertThat(totp.verifyCode(null, "123456")).isFalse();
    }

    @Test
    void generateQrCodeUriContainsOtpauthAndParams() {
        TotpService totp = new TotpService();
        String secret = totp.generateSecret();
        String uri = totp.generateQrCodeUri("DLP", "alice@example.com", secret);

        assertThat(uri).startsWith("otpauth://totp/");
        assertThat(uri).contains("secret=" + secret);
        assertThat(uri).contains("issuer=DLP");
        assertThat(uri).contains("algorithm=SHA1");
        assertThat(uri).contains("digits=6");
        assertThat(uri).contains("period=30");
    }

    @Test
    void generateQrCodeUriEncodesUsername() {
        TotpService totp = new TotpService();
        String secret = totp.generateSecret();
        // username 含 @ 与 . → URL 编码
        String uri = totp.generateQrCodeUri("DLP Corp", "bob@host.io", secret);
        assertThat(uri).startsWith("otpauth://totp/");
        // 空格编码为 +，@ 编码为 %40
        assertThat(uri).contains("issuer=DLP+Corp");
        assertThat(uri).contains("bob%40host.io");
    }
}
