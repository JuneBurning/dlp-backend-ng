package com.dlp.platform.audit.api;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/**
 * 审计导出请求（Req 3.5/3.6）。匹配记录超过上限时拒绝。
 */
public record ExportRequest(
        @NotBlank(message = "channel 不能为空") String channel,
        Instant from,
        Instant to,
        String text
) {
}
