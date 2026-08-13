package com.dlp.platform.platformmgmt.auth.api;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

/**
 * 角色管理 DTO（对接 apps/web-antd/src/api/dlp/users.ts Role 部分）。
 * 标准 RBAC：RoleDto.permissions 为扁平权限码列表（如 ["dashboard:view","users:create"]），
 * 替代旧 {resource: [actions]} JSON map。
 */
public final class RoleApi {

    private RoleApi() {
    }

    public record RoleDto(
            String id,
            String name,
            String description,
            boolean builtIn,
            long userCount,
            boolean forceMfa,
            List<String> permissions
    ) {
    }

    public record RoleListResult(List<RoleDto> items, long total) {
    }

    public record CreateRolePayload(
            @NotBlank String id,
            @NotBlank String name,
            String description,
            boolean forceMfa,
            List<String> permissions
    ) {
    }
}
