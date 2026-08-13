package com.dlp.platform.aidr.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 真实嵌入实现：调用外部嵌入模型 HTTP 端点（design.md §3.10"真实实现调用嵌入模型"）。
 * 激活：{@code dlp.embedding.provider=http}（需 {@link HttpEmbeddingConfiguration} 提供 {@link EmbeddingHttpClient} Bean）。
 * 请求体 {@code {"text": "..."}}，响应 {@code {"vector": [float...]}}。
 */
@Component
@ConditionalOnMissingBean(EmbeddingService.class)
@ConditionalOnProperty(prefix = "dlp.embedding", name = "provider", havingValue = "http")
public class HttpEmbeddingService implements EmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(HttpEmbeddingService.class);

    private final EmbeddingHttpClient httpClient;
    private final ObjectMapper mapper;
    private final String url;
    private final int dimension;

    public HttpEmbeddingService(EmbeddingHttpClient httpClient, ObjectMapper mapper,
                                @Value("${dlp.embedding.http.url:http://localhost:8088/embed}") String url,
                                @Value("${dlp.embedding.dim:8}") int dimension) {
        this.httpClient = httpClient;
        this.mapper = mapper;
        this.url = url;
        this.dimension = Math.max(1, dimension);
        log.info("HTTP 嵌入服务就绪 url={} dim={}", url, dimension);
    }

    @Override
    public float[] embed(String text) {
        String body;
        try {
            body = mapper.writeValueAsString(Map.of("text", text == null ? "" : text));
        } catch (Exception e) {
            throw new IllegalStateException("构建嵌入请求体失败", e);
        }
        String resp = httpClient.post(url, body);
        try {
            JsonNode node = mapper.readTree(resp);
            JsonNode arr = node.get("vector");
            if (arr == null || !arr.isArray()) {
                throw new IllegalStateException("嵌入响应缺少 vector 数组：" + resp);
            }
            float[] v = new float[arr.size()];
            for (int i = 0; i < arr.size(); i++) {
                v[i] = (float) arr.get(i).asDouble();
            }
            return v;
        } catch (Exception e) {
            throw new IllegalStateException("解析嵌入响应失败：" + resp, e);
        }
    }

    @Override
    public int dimension() {
        return dimension;
    }
}
