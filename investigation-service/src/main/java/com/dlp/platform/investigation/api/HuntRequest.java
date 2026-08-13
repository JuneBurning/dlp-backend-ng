package com.dlp.platform.investigation.api;

import jakarta.validation.constraints.NotBlank;

/** IOC 狩猎请求（Req 9.4/9.5）。 */
public record HuntRequest(
        @NotBlank(message = "iocType 不能为空") String iocType,
        @NotBlank(message = "value 不能为空") String value
) {
}
