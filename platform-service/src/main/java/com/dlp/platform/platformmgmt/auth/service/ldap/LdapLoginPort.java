package com.dlp.platform.platformmgmt.auth.service.ldap;

import com.dlp.platform.platformmgmt.auth.api.AuthApi.LdapLoginRequest;
import com.dlp.platform.platformmgmt.auth.api.AuthApi.LoginResult;

/**
 * LDAP 登录端口（始终在 classpath，无 spring-ldap 依赖）。
 * AuthController 经 ObjectProvider 注入此端口，避免直接引用 spring-ldap 类——
 * LDAP 关闭时不触发 LdapAuthService（含 spring-ldap 引用）类加载/校验。
 */
public interface LdapLoginPort {
    LoginResult login(LdapLoginRequest req, String operatorIp, String userAgent);
}
