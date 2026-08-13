package com.dlp.platform.ueba.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** 关系图谱请求（Req 6.2/6.3）。depth ∈ 1-6。 */
public record GraphRequest(@NotNull @Min(1) @Max(6) Integer depth) {
}
