package com.dlp.platform.common.auth;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 手写 HS256 JWT（无外部依赖）+ opaque refresh token 生成/哈希。
 * 共享于 platform-service（签发 access/refresh）与 gateway-service（校验 access 提取租户/用户）。
 * 由 PlatformCommonAutoConfiguration 作为 @Bean（@ConditionalOnMissingBean）注册，允许覆盖。
 *
 * &lt;p&gt;注：platform-service 有其本地同名 @Component（platformmgmt.auth.jwt.JwtTokenService），逻辑一致，两端用同一
 * dlp.auth.jwt-secret 属性，故网关签发/校验的 token 与 platform-service 互通。
 */
public class JwtTokenService {

    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String HEADER = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_DEC = Base64.getUrlDecoder();

    private final byte[] secret;
    private final long accessTtlSeconds;
    private final long refreshTtlSeconds;
    private final ObjectMapper objectMapper;
    private final SecureRandom random = new SecureRandom();

    public JwtTokenService(AuthProperties props, ObjectMapper objectMapper) {
        this.secret = props.jwtSecret().getBytes(StandardCharsets.UTF_8);
        this.accessTtlSeconds = props.accessTokenTtlSeconds();
        this.refreshTtlSeconds = props.refreshTokenTtlSeconds();
        this.objectMapper = objectMapper;
    }

    public long accessTokenTtlSeconds() { return accessTtlSeconds; }

    public long refreshTokenTtlSeconds() { return refreshTtlSeconds; }

    /** 签发 access token。 */
    public String issueAccessToken(String userId, String tenantId, String username, List<String> roles) {
        long now = epochSeconds();
        Map<String, Object> claims = new HashMap<>();
        claims.put("sub", userId);
        claims.put("userId", userId);
        claims.put("tenantId", tenantId);
        claims.put("username", username);
        claims.put("roles", roles);
        claims.put("iat", now);
        claims.put("exp", now + accessTtlSeconds);
        return encode(claims);
    }

    /**
     * 解析并校验 access token。签名错误或过期抛 IllegalArgumentException（由调用方决定 401）。
     */
    public Map<String, Object> parseAccessToken(String token) {
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new IllegalArgumentException("令牌格式非法");
        }
        String signingInput = parts[0] + "." + parts[1];
        byte[] expected = sign(signingInput.getBytes(StandardCharsets.UTF_8));
        byte[] actual;
        try {
            actual = B64_DEC.decode(parts[2]);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("令牌签名非法");
        }
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new IllegalArgumentException("令牌签名非法");
        }
        Map<String, Object> claims;
        try {
            String payload = new String(B64_DEC.decode(parts[1]), StandardCharsets.UTF_8);
            claims = objectMapper.readValue(payload, new TypeReference<>() {
            });
        } catch (Exception e) {
            throw new IllegalArgumentException("令牌载荷非法");
        }
        Object exp = claims.get("exp");
        if (exp instanceof Number n && epochSeconds() > n.longValue()) {
            throw new IllegalArgumentException("令牌已过期");
        }
        return claims;
    }

    /** 生成 opaque refresh token 原文（DB 存其哈希）。 */
    public String issueRefreshTokenValue() {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        return B64.encodeToString(raw);
    }

    /** refresh token 的 SHA-256 哈希（十六进制），用于 DB 唯一存储与查找。 */
    public String hashRefreshToken(String token) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(h.length * 2);
            for (byte b : h) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static List<String> extractRoles(Map<String, Object> claims) {
        Object roles = claims.get("roles");
        if (roles instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }

    private String encode(Map<String, Object> claims) {
        String headerB64 = B64.encodeToString(HEADER.getBytes(StandardCharsets.UTF_8));
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(claims);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        String payloadB64 = B64.encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
        String signingInput = headerB64 + "." + payloadB64;
        byte[] sig = sign(signingInput.getBytes(StandardCharsets.UTF_8));
        return signingInput + "." + B64.encodeToString(sig);
    }

    private byte[] sign(byte[] input) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret, HMAC_SHA256));
            return mac.doFinal(input);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static long epochSeconds() {
        return System.currentTimeMillis() / 1000L;
    }
}
