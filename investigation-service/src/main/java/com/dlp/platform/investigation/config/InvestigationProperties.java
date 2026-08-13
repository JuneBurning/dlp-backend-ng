package com.dlp.platform.investigation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** 调查服务配置（Req 9.1/9.3/9.6/15.4）。 */
@ConfigurationProperties(prefix = "dlp.investigation")
public record InvestigationProperties(
        int maxQueryLength,
        int maxSearchSpanDays,
        int maxSearchResults,
        int maxEvidenceRefs,
        int evidenceRetentionDays
) {
}
