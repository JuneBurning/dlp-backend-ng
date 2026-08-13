package com.dlp.platform.retention.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 保留调度配置。 */
@ConfigurationProperties(prefix = "dlp.retention")
public record RetentionProperties(long purgeFixedDelayMs, long retryDelayMs) {
}
