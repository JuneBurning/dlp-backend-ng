package com.dlp.platform.platformmgmt.auth.web;

import java.util.List;

/**
 * 当前登录用户（由 AuthTenantContextFilter 从 JWT 解析后注入 ThreadLocal）。
 */
public record CurrentUser(
        String userId,
        String tenantId,
        String username,
        List<String> roles
) {
}
