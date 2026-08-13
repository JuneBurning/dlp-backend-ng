package com.dlp.platform.common.storage;

import java.util.List;
import java.util.Map;

/**
 * 向量数据库接缝（Milvus 抽象，Req 10.5）。用于 AIDR 语义检索。
 * 抽象接缝：内存实现为默认兜底，真实实现对接 Milvus/pgvector。
 */
public interface VectorStore {

    /** 写入/更新向量。 */
    void upsert(String tenantId, String id, float[] vector, Map<String, Object> metadata);

    /** 按相似度降序返回 topK 命中。 */
    List<VectorHit> search(String tenantId, float[] queryVector, int topK);
}
