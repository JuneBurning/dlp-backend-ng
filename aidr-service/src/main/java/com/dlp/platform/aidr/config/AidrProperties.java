package com.dlp.platform.aidr.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** AIDR 服务配置（Req 10.3/10.5）。 */
@ConfigurationProperties(prefix = "dlp.aidr")
public record AidrProperties(int maxLogPageSize, int maxTopK, int embeddingDim) {
}
