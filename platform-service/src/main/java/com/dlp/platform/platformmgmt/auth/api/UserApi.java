package com.dlp.platform.platformmgmt.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * 用户管理 DTO（对接 apps/web-antd/src/api/dlp/users.ts）。
 * 标准 RBAC：SystemUser.roles 为角色列表（多角色，替代旧单值 role 字段）。
 */
public final class UserApi {

    private UserApi() {
    }

    /** GET /api/dlp/users 列表项与详情。字段名与前端 SystemUser 对齐。 */
    public record SystemUser(
            String id,
            String username,
            String fullName,
            String email,
            String phone,
            List<String> roles,
            String roleLabel,
            String department,
            String status,
            boolean mfaEnabled,
            String lastLogin,
            String createdAt,
            int loginFailCount,
            int riskScore
    ) {
    }

    public record UserStats(long total, long active, long disabled, long locked, long noMfa) {
    }

    public record UserListResult(List<SystemUser> items, long total, UserStats stats) {
    }

    public record CreateUserPayload(
            @NotBlank String username,
            @NotBlank String fullName,
            @NotBlank String email,
            String phone,
            @NotEmpty List<@NotBlank String> roles,
            @NotBlank String department,
            @NotBlank String password
    ) {
    }

    /** 部分更新：未传字段为 null（roles 为 null 表示不改）。 */
    public record UpdateUserPayload(
            String fullName,
            String email,
            String phone,
            List<String> roles,
            String department,
            String status
    ) {
    }

    /** POST /api/dlp/users/{id}/roles 请求体（分配角色，Req 12.3/12.4）。 */
    public record AssignRolesPayload(
            @NotEmpty List<@NotBlank String> roleIds
    ) {
    }

    /** 角色分配结果。 */
    public record AssignRolesResult(String userId, List<String> roles) {
    }
}
