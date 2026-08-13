package com.dlp.platform.aidr.embedding;

/**
 * 文本嵌入服务抽象（design.md §3.10：语义检索依赖向量库，向量由嵌入模型生成）。
 * <p>实现：{@link HashingEmbeddingService}（默认，签名特征哈希）/ {@code HttpEmbeddingService}（{@code dlp.embedding.provider=http}，调用外部嵌入模型）。
 * 向量维度须与 {@code dlp.vector.milvus.dimension} 一致。
 */
public interface EmbeddingService {

    /** 将文本嵌入为定维向量。 */
    float[] embed(String text);

    /** 嵌入维度。 */
    int dimension();
}
