package com.dlp.platform.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * API 网关（Task 24.1）。统一入口：路由表 + 租户上下文过滤（复用 platform-common）+
 * 限流过滤 + 转发到后端服务域。
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class GatewayServiceApplication {
    public static void main(String[] args) { SpringApplication.run(GatewayServiceApplication.class, args); }
}
