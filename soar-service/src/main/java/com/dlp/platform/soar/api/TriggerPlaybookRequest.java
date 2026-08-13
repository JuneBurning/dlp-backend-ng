package com.dlp.platform.soar.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

/** 触发 playbook（Req 8.1/8.2）。incidentCtx 须含 incidentId。 */
public record TriggerPlaybookRequest(
        @NotBlank String playbookId,
        @NotNull Map<String, Object> incidentCtx
) {
}
