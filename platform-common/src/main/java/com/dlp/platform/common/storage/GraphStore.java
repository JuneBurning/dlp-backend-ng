package com.dlp.platform.common.storage;

import com.dlp.platform.common.model.Relationship;

import java.util.List;

/**
 * 图数据库接缝（NebulaGraph/Neo4j 抽象）。用于 UEBA 关系图谱与 DLP 数据血缘。
 * 抽象接缝：内存实现为默认兜底，真实实现对接 NebulaGraph。
 */
public interface GraphStore {

    /** 写入一条关系边。 */
    void addRelationship(Relationship rel);

    /** 从某资产出发的多跳血缘（relType=derive），最多 maxDepth 层。 */
    LineageGraph lineage(String tenantId, String assetId, int maxDepth);

    /** 与某实体相邻的关系边（双向：from 或 to 等于 entityId）。供 UEBA 多跳扩展。 */
    List<Relationship> neighbors(String tenantId, String entityId);
}
