package com.dlp.platform.platformmgmt.config;

import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.context.TenantContextFilter;
import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.platformmgmt.auth.web.AuthTenantContextFilter;
import com.dlp.platform.platformmgmt.auth.web.RequirePermissionInterceptor;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * platform-service Web 配置。
 * - 注册 {@link AuthTenantContextFilter} 覆盖 platform-common 默认 TenantContextFilter（@ConditionalOnMissingBean）。
 * - 注册 BCrypt 密码编码器（spring-security-crypto，仅 crypto，不引完整 security）。
 * - 注册 {@link RequirePermissionInterceptor}（方法级权限拦截，仅 /api/dlp/**）。
 * {@link AuthProperties} 由 @ConfigurationPropertiesScan 绑定，无需在此 @EnableConfigurationProperties。
 */
@Configuration
public class PlatformServiceWebConfig implements WebMvcConfigurer {

    private final RequirePermissionInterceptor requirePermissionInterceptor;

    public PlatformServiceWebConfig(RequirePermissionInterceptor requirePermissionInterceptor) {
        this.requirePermissionInterceptor = requirePermissionInterceptor;
    }

    @Bean
    public TenantContextFilter tenantContextFilter(ObjectMapper objectMapper, JwtTokenService jwt, AuthProperties props) {
        return new AuthTenantContextFilter(objectMapper, jwt, props);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 仅 /api/dlp/** 受权限拦截；auth/user/menu 路径靠 AuthTenantContextFilter 做 token 认证即可
        registry.addInterceptor(requirePermissionInterceptor).addPathPatterns("/api/dlp/**");
    }
}
