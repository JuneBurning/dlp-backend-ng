package com.dlp.platform.dlp.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * DLP 核心服务配置。
 * - maxBatchHandle: 批量处置事件标识上限（≤500，Req 4.7）
 * - lineageMaxDepth: 数据血缘最大追溯深度（≤5，Req 4.9）
 */
@ConfigurationProperties(prefix = "dlp.center")
public record DlpProperties(int maxBatchHandle, int lineageMaxDepth) {
}
