package com.dlp.platform.investigation.api;

import com.dlp.platform.common.model.Relationship;

import java.util.List;

/**
 * IOC 多跳图扩散结果（design.md §3.9 图数据库 IOC 关联）。
 * 从根 IOC 出发 BFS 扩展到 depth 层的子图：nodes（含根）+ edges + 是否因 depth 截断。
 */
public record IocExpansion(
        String root,
        int depth,
        List<String> nodes,
        List<Relationship> edges,
        boolean truncated
) {
    public IocExpansion {
        nodes = nodes == null ? List.of() : List.copyOf(nodes);
        edges = edges == null ? List.of() : List.copyOf(edges);
    }
}
