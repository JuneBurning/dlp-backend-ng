package com.dlp.platform.common.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 鉴权配置（JWT 密钥 + token TTL + 公共路径白名单 + MFA/LDAP/SMS）。
 * 共享于 platform-service（签发）与 gateway-service（校验），使两端用同一密钥/算法处理同一 JWT。
 * 绑定 dlp.auth.* 属性；由 PlatformCommonAutoConfiguration 经 @EnableConfigurationProperties 注册。
 */
@ConfigurationProperties(prefix = "dlp.auth")
public record AuthProperties(
        String jwtSecret,
        long accessTokenTtlSeconds,
        long refreshTokenTtlSeconds,
        List<String> publicPaths,
        Mfa mfa,
        Ldap ldap,
        Sms sms
) {
    public AuthProperties {
        publicPaths = publicPaths == null ? List.of() : List.copyOf(publicPaths);
        mfa = mfa == null ? new Mfa(null, 0, null) : mfa;
        ldap = ldap == null ? new Ldap(false, null, null, null, null, null, null, null, null, null, false, 0, 0) : ldap;
        sms = sms == null ? new Sms(false, null, 0, 0, 0, null) : sms;
    }

    /** MFA（TOTP）配置。 */
    public record Mfa(String totpIssuer, long tokenTtlSeconds, String secretEncryptKey) {
        public Mfa {
            totpIssuer = (totpIssuer == null || totpIssuer.isBlank()) ? "DLP-Security" : totpIssuer;
            tokenTtlSeconds = tokenTtlSeconds <= 0 ? 300 : tokenTtlSeconds;
            secretEncryptKey = (secretEncryptKey == null || secretEncryptKey.isBlank())
                    ? "dlp-mfa-secret-change-me-please-32bytes" : secretEncryptKey;
        }
    }

    /** LDAP 配置（gated：enabled=false 时 /ldap/login 返回 feature disabled）。 */
    public record Ldap(
            boolean enabled,
            String url,
            String baseDn,
            String bindDn,
            String bindPassword,
            String userSearchBase,
            String userSearchFilter,
            String displayNameAttribute,
            String emailAttribute,
            String departmentAttribute,
            boolean tlsEnabled,
            int connectTimeoutMillis,
            int readTimeoutMillis
    ) {
    }

    /** SMS 配置（gated：provider=log 默认日志+dev 回传 code；provider=aliyun 走阿里云真实下发）。 */
    public record Sms(
            boolean enabled,
            String provider,
            int codeLength,
            int expireSeconds,
            int sendIntervalSeconds,
            Aliyun aliyun
    ) {
        public Sms {
            provider = (provider == null || provider.isBlank()) ? "log" : provider;
            codeLength = codeLength <= 0 ? 6 : codeLength;
            expireSeconds = expireSeconds <= 0 ? 300 : expireSeconds;
            sendIntervalSeconds = sendIntervalSeconds < 0 ? 60 : sendIntervalSeconds;
        }

        public record Aliyun(
                String accessKeyId,
                String accessKeySecret,
                String signName,
                String templateCode,
                String endpoint
        ) {
        }
    }
}
