package com.dlp.platform.stream.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 流处理配置（死信重试与持久化时延参数，Req 14）。
 */
@ConfigurationProperties(prefix = "dlp.stream")
public record StreamProperties(
        long dlqInitialIntervalMs,
        long dlqMaxIntervalMs,
        int dlqMaxAttempts,
        long persistSlackMs
) {
}
