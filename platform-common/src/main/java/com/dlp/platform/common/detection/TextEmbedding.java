package com.dlp.platform.common.detection;

import java.util.Random;

/**
 * 文本伪嵌入（无真 ML 模型时的确定性兜底）。
 * 把文本哈希为种子 → 生成归一化 8 维向量；相同文本→相同向量（余弦=1），
 * 供 VectorStore 余弦相似检索找出"同规则/同严重度"的相似告警（AI 证据分析）。
 * 真实实现可替换为真嵌入模型（接缝：调用方只用 embed(String)→float[]）。
 */
public final class TextEmbedding {

    private static final int DIM = 8;

    private TextEmbedding() {
    }

    public static float[] embed(String text) {
        long seed = text == null ? 0L : text.hashCode();
        Random rng = new Random(seed);
        float[] v = new float[DIM];
        double norm = 0;
        for (int i = 0; i < DIM; i++) {
            v[i] = rng.nextFloat();
            norm += v[i] * v[i];
        }
        if (norm > 0) {
            double n = Math.sqrt(norm);
            for (int i = 0; i < DIM; i++) {
                v[i] = (float) (v[i] / n);
            }
        }
        return v;
    }
}
