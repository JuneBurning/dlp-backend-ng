package com.dlp.platform.etl.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** ETL 服务配置（{@code dlp.etl.*}）。 */
@ConfigurationProperties(prefix = "dlp.etl")
public record EtlProperties(
        long fixedDelayMs,
        boolean schedulingEnabled,
        String configStore,
        String runStore,
        long statsLogInterval
) {
}
