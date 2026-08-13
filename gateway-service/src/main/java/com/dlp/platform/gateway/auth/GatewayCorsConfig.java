package com.dlp.platform.gateway.auth;

import com.dlp.platform.gateway.config.GatewayProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 网关 CORS 装配。允许源来自 {@link GatewayProperties#corsAllowedOrigins()}（默认 {@code *}，dev）。
 * 生产应按域名收紧：设为具体源（逗号分隔）时自动启用 allowCredentials，以支持 cookie/凭证场景。
 */
@Configuration
public class GatewayCorsConfig implements WebMvcConfigurer {

    private final GatewayProperties props;

    public GatewayCorsConfig(GatewayProperties props) {
        this.props = props;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        String origins = props.corsAllowedOrigins();
        boolean all = "*".equals(origins);
        var mapping = registry.addMapping("/**")
                .allowedOriginPatterns(origins.split(","))
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("Content-Type", "Content-Disposition")
                .maxAge(3600);
        // 通配时不允许 credentials（CORS 规范）；指定具体源时启用，支持 cookie/凭证
        if (!all) {
            mapping.allowCredentials(true);
        }
    }
}
