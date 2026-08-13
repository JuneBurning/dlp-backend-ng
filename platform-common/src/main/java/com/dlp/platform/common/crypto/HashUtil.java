package com.dlp.platform.common.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 哈希工具（SHA-256）。用于证据完整性校验与密钥派生（Req 15）。
 */
public final class HashUtil {

    private HashUtil() {
    }

    /** 计算字节内容的 SHA-256 十六进制摘要。 */
    public static String sha256Hex(byte[] content) {
        if (content == null) {
            content = new byte[0];
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content);
            return toHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    /** 计算字符串内容的 SHA-256 十六进制摘要。 */
    public static String sha256Hex(String content) {
        return sha256Hex(content == null ? new byte[0] : content.getBytes(StandardCharsets.UTF_8));
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
