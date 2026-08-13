package com.dlp.platform.platformmgmt.auth.service.ldap;

import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.platformmgmt.auth.repository.UserJpaRepository;
import com.dlp.platform.platformmgmt.auth.service.AuditLogService;
import com.dlp.platform.platformmgmt.auth.service.AuthService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.ldap.core.LdapTemplate;
import org.springframework.ldap.core.support.LdapContextSource;

/**
 * LDAP 装配（gated）：仅当 classpath 有 spring-ldap-core 且 dlp.auth.ldap.enabled=true 时注册。
 * 用字符串形式 @ConditionalOnClass 避免 SDK 缺失时的类加载失败。
 */
@Configuration
@ConditionalOnClass(name = "org.springframework.ldap.core.LdapTemplate")
@ConditionalOnProperty(prefix = "dlp.auth.ldap", name = "enabled", havingValue = "true")
public class LdapAuthConfiguration {

    @Bean
    public LdapContextSource ldapContextSource(AuthProperties props) {
        AuthProperties.Ldap l = props.ldap();
        LdapContextSource cs = new LdapContextSource();
        cs.setUrl(l.url());
        cs.setBase(l.baseDn());
        if (l.bindDn() != null && !l.bindDn().isBlank()) {
            cs.setUserDn(l.bindDn());
            cs.setPassword(l.bindPassword() == null ? "" : l.bindPassword());
        }
        cs.afterPropertiesSet();
        return cs;
    }

    @Bean
    public LdapTemplate ldapTemplate(LdapContextSource cs) {
        return new LdapTemplate(cs);
    }

    @Bean
    public LdapLoginPort ldapAuthService(LdapTemplate ldapTemplate, AuthProperties props,
                                          UserJpaRepository userRepo, AuthService authService,
                                          AuditLogService auditLog) {
        return new LdapAuthService(ldapTemplate, props, userRepo, authService, auditLog);
    }
}
