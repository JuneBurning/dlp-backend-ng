package com.dlp.platform.aidr.embedding;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/**
 * HTTP 嵌入客户端装配。仅当 {@code dlp.embedding.provider=http} 时启用，
 * 提供 {@link EmbeddingHttpClient} Bean（RestTemplate-backed）供 {@link HttpEmbeddingService} 使用。
 */
@Configuration
@ConditionalOnProperty(prefix = "dlp.embedding", name = "provider", havingValue = "http")
public class HttpEmbeddingConfiguration {

    private static final Logger log = LoggerFactory.getLogger(HttpEmbeddingConfiguration.class);

    @Bean
    public EmbeddingHttpClient embeddingHttpClient() {
        RestTemplate restTemplate = new RestTemplate();
        log.info("HTTP 嵌入客户端（RestTemplate）就绪");
        return (url, body) -> restTemplate.postForObject(url, body, String.class);
    }
}
