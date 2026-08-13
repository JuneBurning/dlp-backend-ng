package com.dlp.platform.dlp.dlpapi.web;

import com.dlp.platform.common.context.TenantContextFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * dlp-center Web 装配：以 @Bean TenantContextFilter 注册 {@link DlpTenantContextFilter}，
 * 覆盖 platform-common 默认（@ConditionalOnMissingBean 让位）。仅本服务影响。
 */
@Configuration
public class DlpCenterWebConfig {

    @Bean
    public TenantContextFilter tenantContextFilter(ObjectMapper objectMapper) {
        return new DlpTenantContextFilter(objectMapper);
    }
}
