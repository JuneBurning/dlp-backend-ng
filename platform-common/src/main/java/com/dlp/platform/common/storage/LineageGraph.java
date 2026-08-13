package com.dlp.platform.common.storage;

import com.dlp.platform.common.model.Relationship;

import java.util.List;

/**
 * 数据血缘图（DLP getDataLineage 返回）。从根资产出发的多跳血缘子图，最多 maxDepth 层。
 * truncated=true 表示实际血缘超出请求深度被截断。
 */
public record LineageGraph(
        String rootAssetId,
        List<String> nodes,
        List<Relationship> edges,
        int depth,
        boolean truncated
) {
    public LineageGraph {
        nodes = nodes == null ? List.of() : List.copyOf(nodes);
        edges = edges == null ? List.of() : List.copyOf(edges);
    }
}
