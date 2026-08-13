package com.dlp.platform.investigation.api;

import jakarta.validation.constraints.NotBlank;

/** 证据存入请求（Req 15.1/15.5）。content 为原始内容文本。 */
public record StoreEvidenceRequest(
        @NotBlank String caseId,
        @NotBlank String content
) {
}
