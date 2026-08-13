package com.dlp.platform.platformmgmt;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** 平台管理域（租户/RBAC/MFA/审计日志 + 登录鉴权/用户/角色/租户管理）。 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class PlatformServiceApplication {
    public static void main(String[] args) { SpringApplication.run(PlatformServiceApplication.class, args); }
}
