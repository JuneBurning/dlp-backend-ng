package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.api.AuthApi;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.LoginResult;
import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.platformmgmt.auth.repository.MfaTokenEntity;
import com.dlp.platform.platformmgmt.auth.repository.RefreshTokenEntity;
import com.dlp.platform.platformmgmt.auth.repository.RefreshTokenJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.repository.UserRoleJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService.AuditFact;
import com.dlp.platform.platformmgmt.auth.web.CurrentUser;
import com.dlp.platform.platformmgmt.auth.web.CurrentUserHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 鉴权服务：登录（BCrypt 校验 + 锁定 + MFA 分支）、MFA 验证、登出（吊销 refresh）、刷新（轮换）。
 * 标准 RBAC：登录签 token 时 roles 从 platform_user_roles 查多角色。
 *
 * <p>MFA 流程（与前端 AuthApi.LoginResult.mfaRequired/mfaToken 对接）：
 * 密码通过且用户已启用 MFA → 不签 access/refresh，回 mfaToken（{@link MfaTokenService} 签发、DB 哈希存储）；
 * 前端拿 mfaToken 调 /api/auth/mfa/verify 或 /mfa/recovery，验通过后 {@link #completeLogin} 签发真实 token。
 */
@Service
public class AuthService {

    private static final int MAX_LOGIN_FAILURES = 5;
    private static final long LOCK_SECONDS = 300;

    private final UserJpaRepository userRepo;
    private final UserRoleJpaRepository userRoleRepo;
    private final RefreshTokenJpaRepository refreshRepo;
    private final JwtTokenService jwt;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLog;
    private final TotpMfaService totpMfa;
    private final MfaTokenService mfaTokenService;

    public AuthService(UserJpaRepository userRepo, UserRoleJpaRepository userRoleRepo,
                       RefreshTokenJpaRepository refreshRepo, JwtTokenService jwt,
                       PasswordEncoder passwordEncoder, AuditLogService auditLog,
                       TotpMfaService totpMfa, MfaTokenService mfaTokenService) {
        this.userRepo = userRepo;
        this.userRoleRepo = userRoleRepo;
        this.refreshRepo = refreshRepo;
        this.jwt = jwt;
        this.passwordEncoder = passwordEncoder;
        this.auditLog = auditLog;
        this.totpMfa = totpMfa;
        this.mfaTokenService = mfaTokenService;
    }

    public LoginResult login(AuthApi.LoginRequest req, String operatorIp, String userAgent) {
        UserEntity user = verifyPassword(req.username(), req.password(), operatorIp, userAgent);

        // 命中 MFA：不签发 token，回 mfaToken 待挑战
        if (totpMfa.isUserEnrolled(user)) {
            String mfaToken = mfaTokenService.issue(user);
            auditLog.record(AuditFact.success(user.getTenantId(), user.getUsername(), operatorIp, userAgent,
                    "login", user.getUsername(), null, Map.of("mfa", "pending", "userId", user.getId())));
            return LoginResult.mfaPending(mfaToken, jwt.accessTokenTtlSeconds(), jwt.refreshTokenTtlSeconds());
        }

        return completeLogin(user, operatorIp, userAgent);
    }

    /** MFA 挑战：TOTP 码。 */
    public LoginResult verifyMfa(String mfaToken, String code, String operatorIp, String userAgent) {
        MfaTokenEntity token = mfaTokenService.findValid(mfaToken);
        UserEntity user = userRepo.findById(token.getUserId())
                .orElseThrow(() -> new PlatformException(ErrorCode.AUTH_FAILED, "mfaToken 关联用户不存在"));
        if (!totpMfa.verifyCode(user, code)) {
            int fails = mfaTokenService.recordFailure(token);
            auditLog.record(AuditFact.failure(user.getTenantId(), user.getUsername(), operatorIp, userAgent,
                    "mfa_verify", user.getUsername(), "TOTP 验证码错误（第 " + fails + " 次）"));
            throw new PlatformException(ErrorCode.AUTH_FAILED, "验证码错误");
        }
        mfaTokenService.markConsumed(token);
        return completeLogin(user, operatorIp, userAgent);
    }

    /** MFA 挑战：恢复码兜底。 */
    public LoginResult verifyRecovery(String mfaToken, String recoveryCode, String operatorIp, String userAgent) {
        MfaTokenEntity token = mfaTokenService.findValid(mfaToken);
        UserEntity user = userRepo.findById(token.getUserId())
                .orElseThrow(() -> new PlatformException(ErrorCode.AUTH_FAILED, "mfaToken 关联用户不存在"));
        if (!totpMfa.consumeRecovery(user, recoveryCode)) {
            int fails = mfaTokenService.recordFailure(token);
            auditLog.record(AuditFact.failure(user.getTenantId(), user.getUsername(), operatorIp, userAgent,
                    "mfa_recovery", user.getUsername(), "恢复码错误（第 " + fails + " 次）"));
            throw new PlatformException(ErrorCode.AUTH_FAILED, "恢复码错误");
        }
        mfaTokenService.markConsumed(token);
        return completeLogin(user, operatorIp, userAgent);
    }

    /**
     * SMS MFA 验证通过后由 {@link com.dlp.platform.platformmgmt.auth.service.sms.SmsMfaService} 调用：
     * 消费 mfaToken + 完成登录签发。
     */
    public LoginResult completeMfaLogin(String mfaToken, String operatorIp, String userAgent) {
        MfaTokenEntity token = mfaTokenService.findValid(mfaToken);
        UserEntity user = userRepo.findById(token.getUserId())
                .orElseThrow(() -> new PlatformException(ErrorCode.AUTH_FAILED, "mfaToken 关联用户不存在"));
        mfaTokenService.markConsumed(token);
        auditLog.record(AuditFact.success(user.getTenantId(), user.getUsername(), operatorIp, userAgent,
                "mfa_sms", user.getUsername(), null, Map.of("userId", user.getId())));
        return completeLogin(user, operatorIp, userAgent);
    }

    /**
     * 外部认证（如 LDAP bind）已通过的登录入口：跳过密码校验，直接走 MFA 分支或完成登录。
     * 由 {@link com.dlp.platform.platformmgmt.auth.service.ldap.LdapAuthService} 在 bind 成功后调用。
     */
    public LoginResult loginAuthenticatedUser(UserEntity user, String operatorIp, String userAgent) {
        if (totpMfa.isUserEnrolled(user)) {
            String mfaToken = mfaTokenService.issue(user);
            auditLog.record(AuditFact.success(user.getTenantId(), user.getUsername(), operatorIp, userAgent,
                    "login", user.getUsername(), null, Map.of("mfa", "pending", "src", "ldap")));
            return LoginResult.mfaPending(mfaToken, jwt.accessTokenTtlSeconds(), jwt.refreshTokenTtlSeconds());
        }
        return completeLogin(user, operatorIp, userAgent);
    }

    public void logout(String refreshToken) {
        String hash = jwt.hashRefreshToken(refreshToken);
        refreshRepo.findByTokenHash(hash).ifPresent(rt -> {
            rt.setRevoked(true);
            refreshRepo.save(rt);
        });
        CurrentUser cu = CurrentUserHolder.get();
        auditLog.record(AuditFact.success(null, cu == null ? "unknown" : cu.username(),
                null, null, "logout", cu == null ? "unknown" : cu.username(), null, null));
    }

    public LoginResult refresh(String refreshToken, String operatorIp, String userAgent) {
        String hash = jwt.hashRefreshToken(refreshToken);
        RefreshTokenEntity rt = refreshRepo.findByTokenHash(hash)
                .orElseThrow(() -> new PlatformException(ErrorCode.AUTH_FAILED, "refresh token 无效"));
        if (rt.isRevoked() || rt.getExpiresAt().isBefore(Instant.now())) {
            auditLog.record(AuditFact.failure(rt.getTenantId(), rt.getUserId(), operatorIp, userAgent, "refresh", rt.getUserId(), "refresh token 已失效"));
            throw new PlatformException(ErrorCode.AUTH_FAILED, "refresh token 已失效，请重新登录");
        }
        rt.setRevoked(true);
        refreshRepo.save(rt);

        UserEntity user = userRepo.findById(rt.getUserId())
                .orElseThrow(() -> new PlatformException(ErrorCode.NOT_FOUND, "用户不存在"));
        auditLog.record(AuditFact.success(user.getTenantId(), user.getUsername(), operatorIp, userAgent,
                "refresh", user.getUsername(), null, null));
        return issueTokens(user);
    }

    /**
     * 密码校验（含账号存在性/禁用/锁定/失败计数/锁定）。
     * 成功后归零失败计数、清锁定；状态从 locked 复位 active。
     */
    private UserEntity verifyPassword(String username, String password, String operatorIp, String userAgent) {
        UserEntity user = userRepo.findByUsername(username).orElse(null);
        if (user == null) {
            auditLog.record(AuditFact.failure("system", username, operatorIp, userAgent, "login", username, "用户不存在"));
            throw new PlatformException(ErrorCode.AUTH_FAILED, "用户名或密码错误");
        }
        if ("disabled".equalsIgnoreCase(user.getStatus())) {
            auditLog.record(AuditFact.failure(user.getTenantId(), user.getUsername(), operatorIp, userAgent, "login", username, "账号已禁用"));
            throw new PlatformException(ErrorCode.AUTH_FAILED, "账号已禁用");
        }
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            auditLog.record(AuditFact.failure(user.getTenantId(), user.getUsername(), operatorIp, userAgent, "login", username, "账号已锁定"));
            throw new PlatformException(ErrorCode.AUTH_FAILED, "账号已锁定，请稍后重试");
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            int fails = user.getLoginFailCount() + 1;
            user.setLoginFailCount(fails);
            if (fails >= MAX_LOGIN_FAILURES) {
                user.setLockedUntil(Instant.now().plusSeconds(LOCK_SECONDS));
                user.setStatus("locked");
            }
            user.setUpdatedAt(Instant.now());
            userRepo.save(user);
            auditLog.record(AuditFact.failure(user.getTenantId(), user.getUsername(), operatorIp, userAgent, "login", username, "密码错误"));
            throw new PlatformException(ErrorCode.AUTH_FAILED, "用户名或密码错误");
        }

        user.setLoginFailCount(0);
        user.setLockedUntil(null);
        if ("locked".equalsIgnoreCase(user.getStatus())) {
            user.setStatus("active");
        }
        user.setUpdatedAt(Instant.now());
        userRepo.save(user);
        return user;
    }

    /** 完成登录：签发 access/refresh、记 lastLogin、审计。 */
    private LoginResult completeLogin(UserEntity user, String operatorIp, String userAgent) {
        user.setLastLogin(Instant.now());
        user.setUpdatedAt(Instant.now());
        userRepo.save(user);
        auditLog.record(AuditFact.success(user.getTenantId(), user.getUsername(), operatorIp, userAgent,
                "login", user.getUsername(), null, Map.of("userId", user.getId(), "username", user.getUsername())));
        return issueTokens(user);
    }

    private LoginResult issueTokens(UserEntity user) {
        List<String> roles = rolesOf(user);
        String accessToken = jwt.issueAccessToken(user.getId(), user.getTenantId(), user.getUsername(), roles);
        String refreshToken = issueAndPersistRefresh(user);
        return LoginResult.tokens(accessToken, refreshToken, jwt.accessTokenTtlSeconds(), jwt.refreshTokenTtlSeconds());
    }

    /** 用户的角色列表（多角色，标准 RBAC）。 */
    private List<String> rolesOf(UserEntity user) {
        return userRoleRepo.findByUserIdAndTenantId(user.getId(), user.getTenantId())
                .stream().map(e -> e.getRoleId()).toList();
    }

    private String issueAndPersistRefresh(UserEntity user) {
        String value = jwt.issueRefreshTokenValue();
        RefreshTokenEntity e = new RefreshTokenEntity();
        e.setId(UUID.randomUUID().toString());
        e.setUserId(user.getId());
        e.setTenantId(user.getTenantId());
        e.setTokenHash(jwt.hashRefreshToken(value));
        e.setExpiresAt(Instant.now().plusSeconds(jwt.refreshTokenTtlSeconds()));
        e.setRevoked(false);
        e.setCreatedAt(Instant.now());
        refreshRepo.save(e);
        return value;
    }
}
