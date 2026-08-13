package com.dlp.platform.policy.api;

import jakarta.validation.constraints.NotBlank;

/**
 * 创建策略请求（Req 2.1/2.2）。ruleSpec 为序列化后的 JSON 文本（≤1MB）。
 */
public record CreatePolicyRequest(
        @NotBlank(message = "channel 不能为空") String channel,
        @NotBlank(message = "ruleSpec 不能为空") String ruleSpec
) {
}
