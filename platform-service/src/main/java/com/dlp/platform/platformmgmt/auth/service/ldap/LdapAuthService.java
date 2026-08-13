package com.dlp.platform.platformmgmt.auth.service.ldap;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.LdapLoginRequest;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.LoginResult;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService.AuditFact;
import com.dlp.platform.platformmgmt.auth.service.AuthService;
import org.springframework.ldap.core.AttributesMapper;
import org.springframework.ldap.core.LdapTemplate;
import org.springframework.ldap.core.support.LdapContextSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import javax.naming.NamingException;
import javax.naming.directory.Attributes;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * LDAP 登录服务（gated：dlp.auth.ldap.enabled=true 且 classpath 有 spring-ldap-core 时装配）。
 * 移植自 tmp-auth-jar 的 LdapAuthService：bind 认证 + 同步本地用户 + 走 {@link AuthService#loginAuthenticatedUser}。
 *
 * <p>bind 流程：用 manager 凭证（或匿名）在 userSearchBase 下按 userSearchFilter 查到用户 DN，
 * 再以该 DN + 密码做 bind 校验（LdapTemplate.authenticate）。成功后取属性（displayName/mail/department）同步本地。
 */
public class LdapAuthService implements LdapLoginPort {

    private static final String DEFAULT_TENANT = "t-default";

    private final LdapTemplate ldapTemplate;
    private final AuthProperties props;
    private final UserJpaRepository userRepo;
    private final AuthService authService;
    private final AuditLogService auditLog;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public LdapAuthService(LdapTemplate ldapTemplate, AuthProperties props, UserJpaRepository userRepo,
                           AuthService authService, AuditLogService auditLog) {
        this.ldapTemplate = ldapTemplate;
        this.props = props;
        this.userRepo = userRepo;
        this.authService = authService;
        this.auditLog = auditLog;
    }

    public LoginResult login(LdapLoginRequest req, String operatorIp, String userAgent) {
        AuthProperties.Ldap ldap = props.ldap();
        if (ldap == null || !ldap.enabled()) {
            throw new PlatformException(ErrorCode.BUSINESS_RULE_VIOLATED, "LDAP 登录未启用");
        }
        String username = req.username();
        String filter = ldap.userSearchFilter().replace("{0}", escapeLDAPFilter(username));
        String searchBase = (ldap.userSearchBase() == null || ldap.userSearchBase().isBlank())
                ? ldap.baseDn() : ldap.userSearchBase();

        boolean ok;
        try {
            ok = Boolean.TRUE.equals(ldapTemplate.authenticate(searchBase, filter, req.password()));
        } catch (Exception e) {
            auditLog.record(AuditFact.failure(null, username, operatorIp, userAgent, "ldap_login", username, "LDAP 异常：" + e.getMessage()));
            throw new PlatformException(ErrorCode.AUTH_FAILED, "LDAP 认证异常");
        }
        if (!ok) {
            auditLog.record(AuditFact.failure(null, username, operatorIp, userAgent, "ldap_login", username, "LDAP bind 失败"));
            throw new PlatformException(ErrorCode.AUTH_FAILED, "LDAP 用户名或密码错误");
        }

        // 取属性用于同步本地用户
        LdapAttrs attrs = new LdapAttrs();
        try {
            List<LdapAttrs> found = ldapTemplate.search(searchBase, filter, (AttributesMapper<LdapAttrs>) this::mapAttrs);
            if (!found.isEmpty()) {
                attrs = found.get(0);
            }
        } catch (Exception ignored) {
            // 属性查询失败不阻断登录
        }

        UserEntity user = syncLocalUser(username, attrs);
        auditLog.record(AuditFact.success(user.getTenantId(), user.getUsername(), operatorIp, userAgent,
                "ldap_login", user.getUsername(), null, null));
        return authService.loginAuthenticatedUser(user, operatorIp, userAgent);
    }

    private UserEntity syncLocalUser(String username, LdapAttrs attrs) {
        return userRepo.findByUsername(username).map(u -> {
            if (attrs.displayName != null) {
                u.setRealName(attrs.displayName);
            }
            if (attrs.email != null) {
                u.setEmail(attrs.email);
            }
            if (attrs.department != null) {
                u.setDepartment(attrs.department);
            }
            u.setUpdatedAt(Instant.now());
            return userRepo.save(u);
        }).orElseGet(() -> {
            UserEntity u = new UserEntity();
            u.setId(UUID.randomUUID().toString());
            u.setTenantId(DEFAULT_TENANT);
            u.setUsername(username);
            // 随机高强密码占位：LDAP 用户不走本地密码登录
            u.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
            u.setRealName(attrs.displayName);
            u.setEmail(attrs.email);
            u.setDepartment(attrs.department);
            u.setStatus("active");
            u.setLdapDn(attrs.dn);
            Instant now = Instant.now();
            u.setCreatedAt(now);
            u.setUpdatedAt(now);
            return userRepo.save(u);
        });
    }

    private LdapAttrs mapAttrs(Attributes a) throws NamingException {
        LdapAttrs attrs = new LdapAttrs();
        attrs.displayName = attr(a, props.ldap().displayNameAttribute());
        attrs.email = attr(a, props.ldap().emailAttribute());
        attrs.department = attr(a, props.ldap().departmentAttribute());
        return attrs;
    }

    private static String attr(Attributes a, String name) throws NamingException {
        if (name == null || name.isBlank() || a.get(name) == null) {
            return null;
        }
        return a.get(name).get().toString();
    }

    /** LDAP 过滤器转义，防注入（RFC 4515）。 */
    private static String escapeLDAPFilter(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '\\' -> sb.append("\\5c");
                case '*' -> sb.append("\\2a");
                case '(' -> sb.append("\\28");
                case ')' -> sb.append("\\29");
                case '\0' -> sb.append("\\00");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    private static class LdapAttrs {
        String dn;
        String displayName;
        String email;
        String department;
    }
}
