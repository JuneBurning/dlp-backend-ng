package com.dlp.platform.aidr.embedding;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 默认嵌入实现：基于词 token 的签名特征哈希（hashing trick，如 Vowpal Wabbit）。
 * 相同词 → 向量相近，提供有意义的余弦相似度（非语义模型，但比位置字符哈希更合理）。
 * 激活：{@code dlp.embedding.provider=hashing}（缺省）。
 * 维度取自构造参数，须与 Milvus collection dimension 一致。
 */
@Component
@ConditionalOnMissingBean(EmbeddingService.class)
@ConditionalOnProperty(prefix = "dlp.embedding", name = "provider", havingValue = "hashing", matchIfMissing = true)
public class HashingEmbeddingService implements EmbeddingService {

    private final int dimension;

    public HashingEmbeddingService(int dimension) {
        this.dimension = Math.max(1, dimension);
    }

    @Override
    public float[] embed(String text) {
        float[] v = new float[dimension];
        if (text == null || text.isBlank()) {
            return v;
        }
        String normalized = text.toLowerCase(Locale.ROOT);
        // 按非字母数字分割为 token
        for (String token : normalized.split("[^a-z0-9]+")) {
            if (token.isEmpty()) {
                continue;
            }
            int idx = Math.floorMod(token.hashCode(), dimension);
            int sign = (token.hashCode() >>> 31) == 0 ? 1 : -1;
            v[idx] += sign;
        }
        // L2 归一化，便于余弦相似度
        double norm = 0;
        for (float f : v) {
            norm += f * f;
        }
        if (norm > 0) {
            double sqrt = Math.sqrt(norm);
            for (int i = 0; i < dimension; i++) {
                v[i] = (float) (v[i] / sqrt);
            }
        }
        return v;
    }

    @Override
    public int dimension() {
        return dimension;
    }
}
