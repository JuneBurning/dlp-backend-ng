package com.dlp.platform.platformmgmt.auth.api;

import java.util.List;

/**
 * 鉴权相关 DTO（对接 apps/web-antd/src/api/core/auth.ts、user.ts）。
 */
public final class AuthApi {

    private AuthApi() {
    }

    /** POST /api/auth/login 请求体。 */
    public record LoginRequest(String username, String password) {
    }

    /** POST /api/auth/refresh 与 /api/auth/logout 请求体（前端只发 refreshToken）。 */
    public record RefreshRequest(String refreshToken) {
    }

    /** POST /api/auth/ldap/login 请求体。 */
    public record LdapLoginRequest(String username, String password) {
    }

    /**
     * 登录/刷新/MFA 验证返回 data。
     * mfaRequired/mfaToken 仅在 /login 命中 MFA 时填充（accessToken/refreshToken 此时为 null，由 non_null 省略）；
     * 普通 login/refresh/verify 正常返回 token，mfaRequired=null 省略。
     */
    public record LoginResult(
            String accessToken,
            String refreshToken,
            long accessTokenExpireIn,
            long refreshTokenExpireIn,
            Boolean mfaRequired,
            String mfaToken
    ) {
        /** 普通（无 MFA）登录/刷新结果构造便捷方法。 */
        public static LoginResult tokens(String accessToken, String refreshToken,
                                         long accessExpireIn, long refreshExpireIn) {
            return new LoginResult(accessToken, refreshToken, accessExpireIn, refreshExpireIn, null, null);
        }

        /** MFA 待挑战结果构造便捷方法：不签发 token，只回 mfaToken。 */
        public static LoginResult mfaPending(String mfaToken, long accessExpireIn, long refreshExpireIn) {
            return new LoginResult(null, null, accessExpireIn, refreshExpireIn, true, mfaToken);
        }
    }

    /** GET /api/user/info 返回 data。 */
    public record UserInfo(
            String userId,
            String username,
            String realName,
            String avatar,
            List<String> roles,
            String desc,
            String homePath,
            String token
    ) {
    }

    /** POST /api/user/password/change 请求体（个人中心改密，对接前端 profile password-setting.vue）。 */
    public record ChangePasswordRequest(String oldPassword, String newPassword) {
    }

    // --- MFA 绑定/验证 DTO ---

    /** GET /api/auth/mfa/qrcode 返回 data。 */
    public record MfaEnrollResponse(String qrCodeUri, String secret) {
    }

    /** POST /api/auth/mfa/bind 请求体。 */
    public record MfaBindRequest(String secret, String code) {
    }

    /** POST /api/auth/mfa/bind 返回 data（一次性明文恢复码，提示用户保存）。 */
    public record MfaBindResponse(List<String> recoveryCodes) {
    }

    /** POST /api/auth/mfa/verify 请求体（TOTP）。 */
    public record MfaVerifyRequest(String mfaToken, String code) {
    }

    /** POST /api/auth/mfa/recovery 请求体（恢复码兜底）。 */
    public record RecoveryCodeVerifyRequest(String mfaToken, String recoveryCode) {
    }

    /** POST /api/auth/mfa/sms/send 请求体（phoneNumber 可空，缺省取用户绑定的手机号）。 */
    public record SmsSendRequest(String mfaToken, String phoneNumber) {
    }

    /** POST /api/auth/mfa/sms/verify 请求体。 */
    public record SmsVerifyRequest(String mfaToken, String phoneNumber, String code) {
    }

    /** POST /api/auth/mfa/sms/send 返回 data。code 仅在 provider=log 时回传（dev 联调），aliyun 真实下发时为 null。 */
    public record SmsSendResponse(String maskedPhone, String code, int expireSeconds) {
    }

    /** GET /api/auth/mfa/status 返回 data（绑定页据此展示已绑定/未绑定）。boundAt 为 ISO 即时。 */
    public record MfaStatusResponse(boolean enabled, String mfaType, java.time.Instant boundAt) {
    }
}
