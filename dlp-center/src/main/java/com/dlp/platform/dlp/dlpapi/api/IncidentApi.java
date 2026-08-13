package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.dlp.dlpapi.api.AlertApi.Alert;

import java.util.List;

/**
 * 安全事件（案件）DTO（对接 apps/web-antd/src/api/dlp/incidents.ts + types.ts 的 Incident）。
 * 案件 = JPA（PostgreSQL），可由告警聚合建案或手动建案。
 */
public final class IncidentApi {

    private IncidentApi() {
    }

    /** 事件（字段对齐前端 types.ts 的 Incident）。 */
    public record Incident(
            String id, String title, String severity, String status, String assignee,
            String createdAt, String updatedAt, String duration, int alertCount,
            String description, Double riskScore
    ) {
    }

    public record IncidentListResult(List<Incident> items, long total) {
    }

    /**
     * 统一建案请求（POST /dlp/incidents）。
     * - alertIds 非空：由告警聚合建案（对接 alerts.ts 的 createIncidentFromAlert）。
     * - alertIds 为空：手动建案（对接 incidents.ts 的 createIncident，含 severity/description）。
     */
    public record CreateIncidentRequest(List<String> alertIds, String title,
                                        String severity, String description) {
    }

    public record IncidentCreateResult(String id, String title, String severity,
                                       String status, String createdAt) {
    }

    public record IncidentAlertsResult(List<Alert> items, long total) {
    }

    public record AssignPayload(String assignee) {
    }

    public record UpdateStatusPayload(String status) {
    }
}
