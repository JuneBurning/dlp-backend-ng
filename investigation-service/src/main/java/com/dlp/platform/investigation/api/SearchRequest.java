package com.dlp.platform.investigation.api;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/** 统一搜索请求（Req 9.1/9.3）。query 1-1024 字符；时间跨度≤90天。 */
public record SearchRequest(
        @NotBlank(message = "query 不能为空") String query,
        Instant from,
        Instant to
) {
}
