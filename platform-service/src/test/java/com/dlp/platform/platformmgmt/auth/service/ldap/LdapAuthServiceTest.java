package com.dlp.platform.platformmgmt.auth.service.ldap;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.LdapLoginRequest;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.LoginResult;
import com.dlp.platform.platformmgmt.auth.repository.UserEntity;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService;
import com.dlp.platform.platformmgmt.auth.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ldap.core.AttributesMapper;
import org.springframework.ldap.core.LdapTemplate;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * LDAP 登录服务单元测试（Mockito mock LdapTemplate）。覆盖 disabled、bind 异常、bind 失败、
 * bind 成功+新用户同步/既有用户属性更新、以及 escapeLDAPFilter 防注入（ArgumentCaptor 捕获 filter）。
 */
@ExtendWith(MockitoExtension.class)
class LdapAuthServiceTest {

    @Mock LdapTemplate ldapTemplate;
    @Mock UserJpaRepository userRepo;
    @Mock AuthService authService;
    @Mock AuditLogService auditLog;

    private AuthProperties props;
    private LdapAuthService service;

    @BeforeEach
    void setup() {
        // enabled=true 的 LDAP 配置
        AuthProperties.Ldap ldap = new AuthProperties.Ldap(true, "ldap://host", "dc=example,dc=com",
                "cn=manager", "secret", null, "(uid={0})", "displayName", "mail", "department",
                false, 3000, 3000);
        props = new AuthProperties("dlp-platform-secret-change-me-please-32bytes", 3600, 86400, List.of(),
                null, ldap, null);
        service = new LdapAuthService(ldapTemplate, props, userRepo, authService, auditLog);
    }

    private AuthProperties propsWithLdapDisabled() {
        return new AuthProperties("dlp-platform-secret-change-me-please-32bytes", 3600, 86400, List.of(),
                null, new AuthProperties.Ldap(false, null, null, null, null, null, "(uid={0})",
                        "displayName", "mail", "department", false, 3000, 3000), null);
    }

    @Test
    void login_ldapDisabled_rejected() {
        service = new LdapAuthService(ldapTemplate, propsWithLdapDisabled(), userRepo, authService, auditLog);
        assertThatThrownBy(() -> service.login(new LdapLoginRequest("alice", "pw"), "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.BUSINESS_RULE_VIOLATED);
        verifyNoInteractions(ldapTemplate);
        verify(userRepo, never()).save(any());
    }

    @Test
    void login_authenticateThrows_reportsAuthFailed() {
        when(ldapTemplate.authenticate(anyString(), anyString(), eq("pw"))).thenThrow(new RuntimeException("conn refused"));
        assertThatThrownBy(() -> service.login(new LdapLoginRequest("alice", "pw"), "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
        verify(auditLog).record(argThat(f -> "failure".equals(f.result()) && "ldap_login".equals(f.operationType())));
    }

    @Test
    void login_bindFalse_reportsAuthFailed() {
        when(ldapTemplate.authenticate(anyString(), anyString(), eq("badpw"))).thenReturn(false);
        assertThatThrownBy(() -> service.login(new LdapLoginRequest("alice", "badpw"), "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.AUTH_FAILED);
        verify(userRepo, never()).save(any());
    }

    @Test
    void login_bindTrue_existingUser_syncsAttrsAndDelegates() {
        when(ldapTemplate.authenticate(anyString(), anyString(), eq("pw"))).thenReturn(true);
        when(ldapTemplate.search(anyString(), anyString(), any(AttributesMapper.class))).thenReturn(List.of());
        UserEntity existing = userEntity("alice", true);
        when(userRepo.findByUsername("alice")).thenReturn(Optional.of(existing));
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        LoginResult result = new LoginResult(null, null, 0, 0, null, null);
        when(authService.loginAuthenticatedUser(any(), anyString(), anyString())).thenReturn(result);

        LoginResult out = service.login(new LdapLoginRequest("alice", "pw"), "1.1.1.1", "ua");
        assertThat(out).isSameAs(result);
        // 既有用户应被 save（属性更新）
        verify(userRepo).save(argThat(u -> "alice".equals(u.getUsername())));
        verify(authService).loginAuthenticatedUser(existing, "1.1.1.1", "ua");
    }

    @Test
    void login_bindTrue_newUser_createdWithDefaultTenantAndRandomHash() {
        when(ldapTemplate.authenticate(anyString(), anyString(), eq("pw"))).thenReturn(true);
        when(ldapTemplate.search(anyString(), anyString(), any(AttributesMapper.class))).thenReturn(List.of());
        when(userRepo.findByUsername("newbie")).thenReturn(Optional.empty());
        when(userRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(authService.loginAuthenticatedUser(any(), anyString(), anyString()))
                .thenReturn(new LoginResult(null, null, 0, 0, null, null));

        service.login(new LdapLoginRequest("newbie", "pw"), "1.1.1.1", "ua");

        ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
        verify(userRepo).save(captor.capture());
        UserEntity saved = captor.getValue();
        assertThat(saved.getUsername()).isEqualTo("newbie");
        assertThat(saved.getTenantId()).isEqualTo("t-default");
        assertThat(saved.getStatus()).isEqualTo("active");
        // 占位随机哈希非空且非明文密码
        assertThat(saved.getPasswordHash()).isNotBlank().isNotEqualTo("pw");
    }

    @Test
    void login_specialCharsInUsername_escapedInFilter() {
        when(ldapTemplate.authenticate(anyString(), anyString(), eq("pw"))).thenReturn(false);
        // 用户名含注入字符
        assertThatThrownBy(() -> service.login(new LdapLoginRequest("a*b(c)d\\e", "pw"), "1.1.1.1", "ua"))
                .isInstanceOf(PlatformException.class);

        ArgumentCaptor<String> filter = ArgumentCaptor.forClass(String.class);
        verify(ldapTemplate).authenticate(anyString(), filter.capture(), eq("pw"));
        // 转义后特殊字符不应以原形出现在 filter 中（除被 \\xx 编码后的形式）
        String f = filter.getValue();
        assertThat(f).contains("\\2a").contains("\\28").contains("\\29").contains("\\5c");
        assertThat(f).doesNotContain("(uid=a*b(c)d\\e)");
    }

    private UserEntity userEntity(String username, boolean existing) {
        UserEntity u = new UserEntity();
        if (existing) {
            u.setId("u-" + username);
            u.setTenantId("t-default");
        }
        u.setUsername(username);
        return u;
    }
}
