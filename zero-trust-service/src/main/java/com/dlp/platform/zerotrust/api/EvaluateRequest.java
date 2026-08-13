package com.dlp.platform.zerotrust.api;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/** 信任评估请求（Req 7.1/7.2）。subject/resource/source 必填。 */
public record EvaluateRequest(
        @NotBlank(message = "subject 不能为空") String subject,
        @NotBlank(message = "resource 不能为空") String resource,
        @NotBlank(message = "source 不能为空") String source,
        Map<String, Object> context
) {
}
