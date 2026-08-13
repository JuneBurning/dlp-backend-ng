package com.dlp.platform.investigation.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** 证据收集请求（Req 9.6/9.7）。refs 数量 1-500。 */
public record CollectEvidenceRequest(
        @NotBlank String caseId,
        @NotEmpty(message = "refs 不能为空")
        @Size(max = 500, message = "证据引用不能超过 500 条")
        List<String> refs
) {
}
