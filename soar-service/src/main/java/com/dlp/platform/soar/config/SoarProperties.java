package com.dlp.platform.soar.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** SOAR 服务配置（重试与补偿参数，Req 8.9/8.10）。 */
@ConfigurationProperties(prefix = "dlp.soar")
public record SoarProperties(int retryMaxAttempts, long retryInitialMs, long retryMaxMs) {
}
