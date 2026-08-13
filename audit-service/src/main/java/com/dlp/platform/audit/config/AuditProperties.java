package com.dlp.platform.audit.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 审计服务配置。
 * - maxExportRecords: 导出结果集上限（≤100000，Req 3.6）
 */
@ConfigurationProperties(prefix = "dlp.audit")
public record AuditProperties(int maxExportRecords) {
}
