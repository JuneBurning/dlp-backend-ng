package com.dlp.platform.common.auth;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

/**
 * AES-256-GCM 对称加密器——用于 TOTP 密钥与恢复码落库前加密（静数据保护）。
 * 密钥来自 dlp.auth.mfa.secret-encrypt-key（SHA-256 派生 32 字节），密文 Base64 编码、IV（12B）前缀。
 *
 * <p>仅 platform-service（与任何设置 dlp.auth.jwt-secret 的 auth 服务）实例化；见 PlatformCommonAutoConfiguration。
 */
public class AesGcmEncryptor {

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;

    private final byte[] key;
    private final SecureRandom random = new SecureRandom();

    public AesGcmEncryptor(String secretEncryptKey) {
        String k = (secretEncryptKey == null || secretEncryptKey.isBlank())
                ? "dlp-mfa-secret-change-me-please-32bytes" : secretEncryptKey;
        try {
            this.key = MessageDigest.getInstance("SHA-256").digest(k.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("初始化 AES 密钥失败", e);
        }
    }

    public String encrypt(String plain) {
        if (plain == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            Arrays.fill(ct, (byte) 0);
            return Base64.getEncoder().encodeToString(out);
        } catch (Exception e) {
            throw new IllegalStateException("AES 加密失败", e);
        }
    }

    public String decrypt(String enc) {
        if (enc == null || enc.isBlank()) {
            return null;
        }
        try {
            byte[] all = Base64.getDecoder().decode(enc);
            byte[] iv = Arrays.copyOfRange(all, 0, IV_BYTES);
            byte[] ct = Arrays.copyOfRange(all, IV_BYTES, all.length);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] pt = cipher.doFinal(ct);
            String result = new String(pt, StandardCharsets.UTF_8);
            Arrays.fill(pt, (byte) 0);
            return result;
        } catch (Exception e) {
            throw new IllegalStateException("AES 解密失败", e);
        }
    }
}
