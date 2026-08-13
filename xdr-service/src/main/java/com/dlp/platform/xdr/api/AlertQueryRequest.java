package com.dlp.platform.xdr.api;

import jakarta.validation.constraints.NotBlank;

/** XDR 告警查询请求（Req 5.1/5.2）。domain ∈ cloud/endpoint/network。 */
public record AlertQueryRequest(
        @NotBlank(message = "domain 不能为空") String domain,
        String severity,
        String status,
        String ruleId,
        String text,
        Integer page,
        Integer size
) {
}
