package com.dlp.platform.soar.api;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/** 执行动作请求（Req 8.3/8.4）。 */
public record ExecuteActionRequest(@NotBlank String actionId, Map<String, Object> params) {
}
