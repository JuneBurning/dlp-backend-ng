package com.dlp.platform.common.auth;

import org.apache.commons.codec.binary.Base32;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * TOTP（RFC 6238）自实现——移植自 tmp-auth-jar 的 TotpService.class（无外部 TOTP 库）。
 * HMAC-SHA1 + 20 字节密钥 + Base32 编码 + 6 位码 + 30 秒步长 + ±1 步容差（容忍手机时钟轻微偏差）。
 * QR 码仅返回 otpauth:// URI 字符串，由前端渲染（与 tmp-auth-jar 一致，不引 ZXing）。
 *
 * <p>由 PlatformCommonAutoConfiguration 注册为 @Bean（仅 auth 服务实例化）。
 * 非线程安全点仅限 Mac 实例（每次调用新建），其余静态/只读，作为单例 Bean 安全。
 */
public class TotpService {

    private static final String HMAC_ALGORITHM = "HmacSHA1";
    private static final int SECRET_BYTES = 20;
    private static final int CODE_DIGITS = 6;
    private static final int TIME_STEP_SECONDS = 30;
    private static final int TOLERANCE_STEPS = 1;
    private static final int MODULUS = (int) Math.pow(10, CODE_DIGITS);

    private static final Base32 BASE32 = new Base32();
    private static final SecureRandom RANDOM = new SecureRandom();

    /** 生成新密钥：20 随机字节 → Base32（去填充）。 */
    public String generateSecret() {
        byte[] secretBytes = new byte[SECRET_BYTES];
        RANDOM.nextBytes(secretBytes);
        return BASE32.encodeToString(secretBytes).replace("=", "");
    }

    /** 生成 otpauth:// URI，供前端渲染二维码。 */
    public String generateQrCodeUri(String issuer, String username, String secret) {
        return String.format(
                "otpauth://totp/%s?secret=%s&issuer=%s&algorithm=SHA1&digits=%d&period=%d",
                urlEncode(username), secret, urlEncode(issuer), CODE_DIGITS, TIME_STEP_SECONDS);
    }

    /** 校验 6 位码：±TOLERANCE_STEPS 步长容差。 */
    public boolean verifyCode(String secret, String code) {
        if (secret == null || secret.isBlank() || code == null || code.length() != CODE_DIGITS) {
            return false;
        }
        long currentTimeStep = System.currentTimeMillis() / 1000 / TIME_STEP_SECONDS;
        for (int offset = -TOLERANCE_STEPS; offset <= TOLERANCE_STEPS; offset++) {
            String expected = generateCode(secret, currentTimeStep + offset);
            if (constantTimeEquals(expected, code)) {
                return true;
            }
        }
        return false;
    }

    /** 当前时间步的 6 位码（用于绑定/测试时由可信方生成）。 */
    public String currentCode(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("secret 缺失");
        }
        long currentTimeStep = System.currentTimeMillis() / 1000 / TIME_STEP_SECONDS;
        return generateCode(secret, currentTimeStep);
    }

    private String generateCode(String secret, long timeIndex) {
        byte[] key = BASE32.decode(secret);
        byte[] timeBytes = ByteBuffer.allocate(8).putLong(timeIndex).array();
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(timeBytes);
            int offset = hash[hash.length - 1] & 0xF;
            int truncated = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            int code = truncated % MODULUS;
            return String.format("%0" + CODE_DIGITS + "d", code);
        } catch (Exception e) {
            throw new IllegalStateException("TOTP 生成失败", e);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) {
            return false;
        }
        int r = 0;
        for (int i = 0; i < a.length(); i++) {
            r |= a.charAt(i) ^ b.charAt(i);
        }
        return r == 0;
    }

    private static String urlEncode(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }
}
