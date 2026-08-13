package com.dlp.platform.soar.api;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

/** 注册第三方集成（Req 8.7）。 */
public record RegisterIntegrationRequest(@NotBlank String name, Map<String, Object> config) {
}
