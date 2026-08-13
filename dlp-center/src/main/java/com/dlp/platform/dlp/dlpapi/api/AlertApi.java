package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * 告警队列 DTO（对接 apps/web-antd/src/api/dlp/alerts.ts + types.ts 的 Alert）。
 * 告警队列 = JPA（PostgreSQL，分析师工作面），机器告警摄取仍由 OpenSearch AlertStore 承载。
 */
public final class AlertApi {

    private AlertApi() {
    }

    /** 告警（字段对齐前端 types.ts 的 Alert）。 */
    public record Alert(
            String id, String severity, String title, String user, String hostname,
            String source, String time, String status, String description, String filePath,
            Long fileSize, String destUrl, String ruleId, String ruleName
    ) {
    }

    public record AlertListResult(List<Alert> items, long total) {
    }

    public record UpdateAlertStatusPayload(String status) {
    }

    public record BatchAlertsPayload(List<String> ids, String action) {
    }

    /** POST /dlp/incidents（创建案件）。alertIds 非空时由告警聚合建案；否则手动建案。 */
    public record CreateIncidentPayload(List<String> alertIds, String title) {
    }
}
