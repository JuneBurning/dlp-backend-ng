package com.dlp.platform.common.model;

import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.ValidationException;

import java.util.List;
import java.util.UUID;

/**
 * 检测产生的告警。写入 ES + ClickHouse。
 * 幂等键为 eventId + ruleId（Req 5.5/14.2）。
 */
public record Alert(
        String alertId,
        String tenantId,
        String ruleId,
        AlertSeverity severity,
        double riskScore,
        List<String> relatedEventIds,
        AlertStatus status,
        String domain
) implements java.io.Serializable {

    public Alert {
        if (alertId == null || alertId.isBlank()) {
            alertId = UUID.randomUUID().toString();
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw new ValidationException(ErrorCode.TENANT_ID_MISSING, "Alert 缺失 tenantId");
        }
        if (ruleId == null || ruleId.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "ruleId 不能为空");
        }
        if (severity == null) {
            severity = AlertSeverity.MEDIUM;
        }
        if (status == null) {
            status = AlertStatus.NEW;
        }
        relatedEventIds = relatedEventIds == null ? List.of() : List.copyOf(relatedEventIds);
    }

    /** 幂等键：eventId + ruleId（以 relatedEventIds 单元素或显式键）。 */
    public String idempotencyKey() {
        return ruleId + ":" + (relatedEventIds.isEmpty() ? alertId : relatedEventIds.get(0));
    }
}
