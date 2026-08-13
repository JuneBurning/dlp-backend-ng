package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * DLP 部门 DTO（对接 apps/web-antd/src/api/dlp/user-mgmt-ext.ts 的 getDepartmentTree）。
 * 树形结构：根节点 parentId=null，子节点挂载到 children。
 */
public final class DepartmentApi {

    private DepartmentApi() {
    }

    public record DepartmentNode(
            String id,
            String name,
            String parentId,
            int level,
            String managerId,
            String managerName,
            int userCount,
            int avgRiskScore,
            String createdAt,
            List<DepartmentNode> children
    ) {
    }
}
