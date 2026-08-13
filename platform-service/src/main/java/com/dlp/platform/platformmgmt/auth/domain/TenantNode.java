package com.dlp.platform.platformmgmt.auth.domain;

import java.time.Instant;
import java.util.List;

/**
 * 租户节点（对接前端 TenantNode，支持父子树）。
 * children 为 service 组装；实体层扁平存储 parent_id。
 */
public record TenantNode(
        String id,
        String name,
        String parentId,
        String status,
        String isolationMode,
        String plan,
        String adminContact,
        int orgUnitCount,
        int adminSeatCount,
        int protectedEntityCount,
        Instant createdAt,
        List<TenantNode> children
) {
    public TenantNode {
        children = children == null ? List.of() : List.copyOf(children);
    }
}
