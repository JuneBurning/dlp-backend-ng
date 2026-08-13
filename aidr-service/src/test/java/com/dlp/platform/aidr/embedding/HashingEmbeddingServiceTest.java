package com.dlp.platform.aidr.embedding;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * HashingEmbeddingService 单元测试。覆盖 dimension、空输入零向量、确定性、L2 归一化、
 * 相同词使向量相近（余弦相似度高于无关文本）、维度下界保护。
 */
class HashingEmbeddingServiceTest {

    private static double l2(float[] v) {
        double s = 0;
        for (float f : v) s += f * f;
        return Math.sqrt(s);
    }

    private static double cos(float[] a, float[] b) {
        double dot = 0;
        for (int i = 0; i < a.length; i++) dot += a[i] * b[i];
        return dot; // 均已 L2 归一化，dot 即余弦
    }

    @Test
    void dimension_returnsConfigured() {
        assertThat(new HashingEmbeddingService(128).dimension()).isEqualTo(128);
    }

    @Test
    void dimension_zeroClampedToOne() {
        assertThat(new HashingEmbeddingService(0).dimension()).isEqualTo(1);
        assertThat(new HashingEmbeddingService(-5).dimension()).isEqualTo(1);
    }

    @Test
    void embed_nullOrBlank_returnsZeroVector() {
        HashingEmbeddingService svc = new HashingEmbeddingService(64);
        assertThat(svc.embed(null)).hasSize(64).containsOnly(0f);
        assertThat(svc.embed("   ")).hasSize(64).containsOnly(0f);
        assertThat(svc.embed("")).containsOnly(0f);
    }

    @Test
    void embed_isDeterministic() {
        HashingEmbeddingService svc = new HashingEmbeddingService(64);
        float[] a = svc.embed("security alert incident");
        float[] b = svc.embed("security alert incident");
        assertThat(a).containsExactly(b);
    }

    @Test
    void embed_isL2Normalized() {
        HashingEmbeddingService svc = new HashingEmbeddingService(64);
        float[] v = svc.embed("data loss prevention platform");
        assertThat(l2(v)).isCloseTo(1.0, within(1e-5));
    }

    @Test
    void embed_caseInsensitive_sameVector() {
        HashingEmbeddingService svc = new HashingEmbeddingService(64);
        float[] a = svc.embed("Security Alert");
        float[] b = svc.embed("security alert");
        assertThat(a).containsExactly(b);
    }

    @Test
    void sharedTokens_moreSimilarThanUnrelated() {
        HashingEmbeddingService svc = new HashingEmbeddingService(256);
        float[] base = svc.embed("security alert incident response");
        float[] related = svc.embed("security alert investigation");
        float[] unrelated = svc.embed("kitchen recipe pasta cooking");
        double simRelated = cos(base, related);
        double simUnrelated = cos(base, unrelated);
        // 共享 security/alert 的相关文本相似度严格高于无关文本
        assertThat(simRelated).isGreaterThan(simUnrelated);
        // 无关文本余弦可能为 0
        assertThat(simUnrelated).isLessThanOrEqualTo(0.0001);
    }

    @Test
    void embed_identicalTexts_cosineOne() {
        HashingEmbeddingService svc = new HashingEmbeddingService(128);
        float[] a = svc.embed("malware detection engine");
        float[] b = svc.embed("malware detection engine");
        assertThat(cos(a, b)).isCloseTo(1.0, within(1e-5));
    }
}
