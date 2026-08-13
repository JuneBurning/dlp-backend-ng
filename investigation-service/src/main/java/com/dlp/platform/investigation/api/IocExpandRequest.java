package com.dlp.platform.investigation.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** IOC 多跳图扩散请求（POST /api/investigation/ioc/expand）。 */
public record IocExpandRequest(
        @NotBlank(message = "iocType 不能为空") String iocType,
        @NotBlank(message = "value 不能为空") String value,
        @Min(value = 1, message = "depth 至少 1")
        @Max(value = 5, message = "depth 至多 5")
        int depth
) {
}
