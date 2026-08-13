package com.dlp.platform.ingest.domain;

import jakarta.validation.constraints.NotBlank;

/**
 * Agent 注册元数据（Req 1.5/1.6）。必填字段：agentId、host、platform、version。
 * tenantId 来自请求上下文（X-Tenant-Id），不在请求体中。
 */
public record AgentInfo(
        @NotBlank(message = "agentId 不能为空") String agentId,
        @NotBlank(message = "host 不能为空") String host,
        @NotBlank(message = "platform 不能为空") String platform,
        @NotBlank(message = "version 不能为空") String version
) {
}
