package com.dlp.platform.platformmgmt.auth.domain;

import java.time.Instant;

/**
 * 角色定义（对接前端 Role）。
 * permissionsJson 为 JSON 文本（{resource: [actions]}），由 service 层解析/序列化。
 * userCount 不持久化，由 service 统计。
 */
public record RoleDef(
        String id,
        String tenantId,
        String name,
        String description,
        boolean builtIn,
        boolean forceMfa,
        String permissionsJson,
        Instant createdAt
) {
}
