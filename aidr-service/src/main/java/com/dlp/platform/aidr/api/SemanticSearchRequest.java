package com.dlp.platform.aidr.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** 语义检索请求（Req 10.5/10.6）。topK 1-100。 */
public record SemanticSearchRequest(
        @NotBlank(message = "prompt 不能为空") String prompt,
        @NotNull @Min(1) @Max(100) Integer topK
) {
}
