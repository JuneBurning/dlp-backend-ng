package com.dlp.platform.aidr.embedding;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * {@link HttpEmbeddingService} 单测：用 lambda 替换 {@link EmbeddingHttpClient}，无需真实嵌入模型 server。
 * 验证请求体构造 + 响应 vector 解析 + 错误分支。
 */
class HttpEmbeddingServiceTest {

    private static final String URL = "http://embed-server:8088/embed";

    @Test
    void embed_parsesVectorResponse() {
        EmbeddingHttpClient client = (url, body) -> {
            assertThat(url).isEqualTo(URL);
            assertThat(body).contains("\"text\":\"hello\"");
            return "{\"vector\":[0.1,0.2,0.3]}";
        };
        HttpEmbeddingService svc = new HttpEmbeddingService(client, new ObjectMapper(), URL, 3);

        float[] v = svc.embed("hello");

        assertThat(v).containsExactly(0.1f, 0.2f, 0.3f);
        assertThat(svc.dimension()).isEqualTo(3);
    }

    @Test
    void embed_nullTextSendsEmptyString() {
        EmbeddingHttpClient client = (url, body) -> {
            assertThat(body).contains("\"text\":\"\"");
            return "{\"vector\":[0.0]}";
        };
        HttpEmbeddingService svc = new HttpEmbeddingService(client, new ObjectMapper(), URL, 1);
        assertThat(svc.embed(null)).hasSize(1);
    }

    @Test
    void embed_missingVectorArray_rejected() {
        EmbeddingHttpClient client = (url, body) -> "{\"error\":\"bad\"}";
        HttpEmbeddingService svc = new HttpEmbeddingService(client, new ObjectMapper(), URL, 1);
        assertThatThrownBy(() -> svc.embed("x")).isInstanceOf(IllegalStateException.class);
    }
}
