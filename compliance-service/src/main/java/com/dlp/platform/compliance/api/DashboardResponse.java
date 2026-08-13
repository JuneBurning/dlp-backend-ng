package com.dlp.platform.compliance.api;

import java.util.Map;

/** 合规仪表盘响应（Req 11.1）。 */
public record DashboardResponse(String tenantId, Map<String, Object> metrics, long generatedAt) {
}
