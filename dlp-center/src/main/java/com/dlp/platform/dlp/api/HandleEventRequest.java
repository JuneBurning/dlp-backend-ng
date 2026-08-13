package com.dlp.platform.dlp.api;

import jakarta.validation.constraints.NotBlank;

/** 单事件处置请求（Req 4.4/4.5）。eventId 从路径取。 */
public record HandleEventRequest(
        @NotBlank(message = "action 不能为空") String action,
        String operator
) {
}
