package com.dlp.platform.compliance.api;

import java.time.Instant;

/** 报表导出结果（Req 11.3/11.4）。 */
public record ReportResponse(String objectRef, long bytes, Instant generatedAt) {

    public ReportResponse {
        if (generatedAt == null) {
            generatedAt = Instant.now();
        }
    }
}
