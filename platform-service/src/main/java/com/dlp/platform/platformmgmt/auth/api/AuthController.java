package com.dlp.platform.platformmgmt.auth.api;

import com.dlp.platform.platformmgmt.auth.api.AuthApi.LdapLoginRequest;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.LoginResult;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.MfaBindRequest;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.MfaBindResponse;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.MfaEnrollResponse;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.MfaStatusResponse;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.MfaVerifyRequest;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.RecoveryCodeVerifyRequest;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.SmsSendRequest;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.SmsSendResponse;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.SmsVerifyRequest;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuthService;
import com.dlp.platform.platformmgmt.auth.service.TotpMfaService;
import com.dlp.platform.platformmgmt.auth.service.UserAccessService;
import com.dlp.platform.platformmgmt.auth.service.ldap.LdapLoginPort;
import com.dlp.platform.platformmgmt.auth.service.sms.SmsMfaService;
import com.dlp.platform.platformmgmt.auth.web.CurrentUser;
import com.dlp.platform.platformmgmt.auth.web.CurrentUserHolder;
import com.dlp.platform.platformmgmt.auth.web.RequestUtil;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.exception.PlatformException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 鉴权接口（对接前端 core/auth.ts）：
 * POST /api/auth/login、/logout、/refresh、/mfa/verify、/mfa/recovery、/mfa/bind、/ldap/login；
 * GET  /api/auth/codes、/mfa/qrcode；POST /mfa/disable。
 *
 * <p>公共路径（无需 Bearer，见 application.yml public-paths）：/login、/refresh、/mfa/verify、
 * /mfa/recovery、/mfa/sms/send、/mfa/sms/verify、/ldap/login。
 * 其余（/codes、/mfa/qrcode、/mfa/bind、/mfa/disable）需 Bearer access token。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final UserAccessService userAccessService;
    private final TotpMfaService totpMfaService;
    private final SmsMfaService smsMfaService;
    private final UserJpaRepository userRepo;
    private final ObjectProvider<LdapLoginPort> ldapServiceProvider;
    private final AuthProperties authProperties;

    public AuthController(AuthService authService, UserAccessService userAccessService,
                          TotpMfaService totpMfaService, SmsMfaService smsMfaService,
                          UserJpaRepository userRepo,
                          ObjectProvider<LdapLoginPort> ldapServiceProvider,
                          AuthProperties authProperties) {
        this.authService = authService;
        this.userAccessService = userAccessService;
        this.totpMfaService = totpMfaService;
        this.smsMfaService = smsMfaService;
        this.userRepo = userRepo;
        this.ldapServiceProvider = ldapServiceProvider;
        this.authProperties = authProperties;
    }

    @PostMapping("/login")
    public ApiResult<LoginResult> login(@RequestBody AuthApi.LoginRequest req, HttpServletRequest http) {
        return ApiResult.ok(authService.login(req, RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }

    @PostMapping("/logout")
    public ApiResult<Void> logout(@RequestBody AuthApi.RefreshRequest req) {
        authService.logout(req.refreshToken());
        return ApiResult.ok();
    }

    @PostMapping("/refresh")
    public ApiResult<LoginResult> refresh(@RequestBody AuthApi.RefreshRequest req, HttpServletRequest http) {
        return ApiResult.ok(authService.refresh(req.refreshToken(), RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }

    @GetMapping("/codes")
    public ApiResult<List<String>> codes() {
        return ApiResult.ok(userAccessService.currentAccessCodes());
    }

    // --- MFA ---

    /** MFA 挑战：TOTP 码（公共路径，凭 mfaToken）。 */
    @PostMapping("/mfa/verify")
    public ApiResult<LoginResult> verifyMfa(@RequestBody MfaVerifyRequest req, HttpServletRequest http) {
        return ApiResult.ok(authService.verifyMfa(req.mfaToken(), req.code(),
                RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }

    /** MFA 挑战：恢复码兜底（公共路径，凭 mfaToken）。 */
    @PostMapping("/mfa/recovery")
    public ApiResult<LoginResult> verifyRecovery(@RequestBody RecoveryCodeVerifyRequest req, HttpServletRequest http) {
        return ApiResult.ok(authService.verifyRecovery(req.mfaToken(), req.recoveryCode(),
                RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }

    /** 生成 TOTP 密钥 + otpauth URI（需 Bearer；不落库，绑定成功后才持久化）。 */
    @GetMapping("/mfa/qrcode")
    public ApiResult<MfaEnrollResponse> enrollMfa() {
        UserEntity user = currentUser();
        return ApiResult.ok(totpMfaService.enroll(user));
    }

    /** 查询当前用户 MFA 绑定状态（需 Bearer）。 */
    @GetMapping("/mfa/status")
    public ApiResult<MfaStatusResponse> mfaStatus() {
        UserEntity user = currentUser();
        TotpMfaService.MfaStatus s = totpMfaService.status(user);
        return ApiResult.ok(new MfaStatusResponse(s.enabled(), s.mfaType(), s.boundAt()));
    }

    /** 绑定 TOTP：校验码通过后加密密钥 + 恢复码落库，返回一次性明文恢复码（需 Bearer）。 */
    @PostMapping("/mfa/bind")
    public ApiResult<MfaBindResponse> bindMfa(@RequestBody MfaBindRequest req) {
        UserEntity user = currentUser();
        return ApiResult.ok(totpMfaService.bind(user, req.secret(), req.code()));
    }

    /** 关闭 MFA（需 Bearer）。 */
    @PostMapping("/mfa/disable")
    public ApiResult<Void> disableMfa() {
        UserEntity user = currentUser();
        totpMfaService.disable(user);
        userRepo.save(user);
        return ApiResult.ok();
    }

    // --- SMS MFA（公共路径，凭 mfaToken）---

    /** 发送短信验证码（provider=log 时响应回传 code 便于 dev 联调）。 */
    @PostMapping("/mfa/sms/send")
    public ApiResult<SmsSendResponse> sendSmsCode(@RequestBody SmsSendRequest req, HttpServletRequest http) {
        return ApiResult.ok(smsMfaService.sendCode(req.mfaToken(), req.phoneNumber(),
                RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }

    /** 校验短信验证码 → 通过则签发 token。 */
    @PostMapping("/mfa/sms/verify")
    public ApiResult<LoginResult> verifySmsCode(@RequestBody SmsVerifyRequest req, HttpServletRequest http) {
        return ApiResult.ok(smsMfaService.verifyCode(req.mfaToken(), req.phoneNumber(), req.code(),
                RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }

    private UserEntity currentUser() {
        CurrentUser cu = CurrentUserHolder.require();
        return userRepo.findById(cu.userId())
                .orElseThrow(() -> new IllegalStateException("当前登录用户不存在：" + cu.userId()));
    }

    // --- LDAP 登录（公共路径，凭账号密码；gated） ---

    @PostMapping("/ldap/login")
    public ApiResult<LoginResult> ldapLogin(@RequestBody LdapLoginRequest req, HttpServletRequest http) {
        AuthProperties.Ldap ldap = authProperties.ldap();
        if (ldap == null || !ldap.enabled()) {
            throw new PlatformException(ErrorCode.BUSINESS_RULE_VIOLATED, "LDAP 登录未启用");
        }
        LdapLoginPort svc = ldapServiceProvider.getIfAvailable();
        if (svc == null) {
            throw new PlatformException(ErrorCode.BUSINESS_RULE_VIOLATED, "LDAP 已启用但 spring-ldap-core 未在 classpath");
        }
        return ApiResult.ok(svc.login(req, RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }
}
