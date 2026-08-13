package com.dlp.platform.ingest.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 摄取服务配置。
 * - maxBatchCount: 单批次最大事件数（≤10000，Req 1.2）
 * - maxBatchBytes: 单批次最大字节数（≤10MB，Req 1.2）
 * - rateLimitCapacity / refillPerSec: 令牌桶容量与每秒补充速率（Req 1.8）
 */
@ConfigurationProperties(prefix = "dlp.ingest")
public record IngestProperties(
        int maxBatchCount,
        int maxBatchBytes,
        int rateLimitCapacity,
        int rateLimitRefillPerSec,
        int agentTokenLifetimeSeconds
) {
}
