package com.dlp.platform.gateway.auth;

import com.dlp.platform.common.auth.AuthProperties;
import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.common.context.TenantContextFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 网关鉴权装配：以 @Bean TenantContextFilter 注册 {@link GatewayJwtFilter}，
 * 覆盖 platform-common 默认的 X-Tenant-Id 过滤器（@ConditionalOnMissingBean 让位）。
 * 与 platform-service 的 PlatformServiceWebConfig 同构（后者注册 AuthTenantContextFilter）。
 */
@Configuration
public class GatewayAuthConfig {

    @Bean
    public TenantContextFilter tenantContextFilter(ObjectMapper objectMapper, JwtTokenService jwt, AuthProperties props) {
        return new GatewayJwtFilter(objectMapper, jwt, props.publicPaths());
    }
}
