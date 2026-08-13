package com.dlp.platform.aidr.embedding;

/**
 * 嵌入模型 HTTP 客户端接缝（便于 {@link HttpEmbeddingService} 单测，无需真实 HTTP server）。
 * 生产实现用 RestTemplate POST 文本到嵌入模型端点，返回响应体字符串。
 */
@FunctionalInterface
public interface EmbeddingHttpClient {

    /** POST jsonBody 到 url，返回响应体字符串。 */
    String post(String url, String jsonBody);
}
