package com.dlp.platform.platformmgmt.auth.domain;

import java.time.Instant;

/**
 * 审计日志条目（对接前端 AuditLogEntry）。
 * beforeSnapshotJson/afterSnapshotJson 为 JSON 文本；service 层解析为对象输出。
 */
public record AuditLogRecord(
        String id,
        String tenantId,
        Instant time,
        String operator,
        String operatorIp,
        String operationType,
        String operationTarget,
        String result,
        String errorMessage,
        String beforeSnapshotJson,
        String afterSnapshotJson,
        String sessionId,
        String userAgent
) {
}
