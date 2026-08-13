package com.dlp.platform.platformmgmt.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 平台管理配置（MFA，Req 12.5–12.7；初始管理员播种）。 */
@ConfigurationProperties(prefix = "dlp.platform")
public record PlatformProperties(int mfaValiditySeconds, int mfaMaxFailures, int mfaLockSeconds, Init init) {

    /** 默认管理员播种配置：生产可用 dlp.platform.init.enabled=false 关闭，或覆盖账号/密码/租户/角色。 */
    public record Init(Boolean enabled, String defaultAdminUsername, String defaultAdminPassword,
                       String defaultTenant, String superAdminRole) {
        public Init {
            if (enabled == null) {
                enabled = true;
            }
            if (defaultAdminUsername == null || defaultAdminUsername.isBlank()) {
                defaultAdminUsername = "admin";
            }
            if (defaultAdminPassword == null || defaultAdminPassword.isBlank()) {
                defaultAdminPassword = "admin123";
            }
            if (defaultTenant == null || defaultTenant.isBlank()) {
                defaultTenant = "t-default";
            }
            if (superAdminRole == null || superAdminRole.isBlank()) {
                superAdminRole = "super_admin";
            }
        }
    }

    /** 兼容旧绑定：未配置 init 时回退到默认（enabled=true, admin/admin123）。 */
    public PlatformProperties {
        if (init == null) {
            init = new Init(null, null, null, null, null);
        }
    }
}
