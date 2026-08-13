package com.dlp.platform.dlp.api;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

/** 敏感数据扫描请求（Req 4.11/4.12）。 */
public record ScanRequest(
        @NotBlank(message = "target 不能为空") String target,
        List<String> patterns
) {
}
