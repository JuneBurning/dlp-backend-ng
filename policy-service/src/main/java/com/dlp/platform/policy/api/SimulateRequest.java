package com.dlp.platform.policy.api;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/**
 * 策略模拟请求体（Req 2.3）。policyId 从请求路径取，此处仅含样本事件。
 */
public record SimulateRequest(
        @NotNull @NotEmpty(message = "events 不能为空")
        @Size(max = 10000, message = "样本事件数不能超过 10000")
        List<Map<String, Object>> events
) {
}
