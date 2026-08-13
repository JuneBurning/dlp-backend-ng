package com.dlp.platform.platformmgmt.auth.domain;

import java.time.Instant;

/**
 * 用户账号（对接前端 SystemUser 与 /user/info）。
 * realName 对应前端 SystemUser.fullName 与 UserInfo.realName（DB 列 real_name）。
 */
public record UserAccount(
        String id,
        String tenantId,
        String username,
        String passwordHash,
        String realName,
        String avatar,
        String email,
        String phone,
        String department,
        String role,
        String status,
        boolean mfaEnabled,
        int loginFailCount,
        Instant lockedUntil,
        Instant lastLogin,
        int riskScore,
        Instant createdAt,
        Instant updatedAt
) {
}
