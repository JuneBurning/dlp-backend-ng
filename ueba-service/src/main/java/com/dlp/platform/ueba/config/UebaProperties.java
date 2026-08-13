package com.dlp.platform.ueba.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** UEBA 服务配置（Req 6.2/6.3/6.7）。 */
@ConfigurationProperties(prefix = "dlp.ueba")
public record UebaProperties(int graphTimeoutSeconds, int maxDepth) {
}
