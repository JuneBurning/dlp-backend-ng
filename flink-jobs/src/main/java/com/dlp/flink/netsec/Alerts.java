package com.dlp.flink.netsec;

import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.model.Alert;

import java.util.List;
import java.util.UUID;

/**
 * 网络检测告警构建器。
 *
 * <p>alertId 采用确定性合成（ruleId + 维度 + 时间桶），使同一(键,窗口)的重复匹配在下游
 * alertStore/idempotency 自然去重（{@code Alert.idempotencyKey()} = ruleId:relatedEventId）。
 */
public final class Alerts {

    private Alerts() {
    }

    public static Alert of(String tenantId, String ruleId, String domain, AlertSeverity severity,
                           double riskScore, String eventId, String dedupDims, long windowBucketMs) {
        String stableId = "alert-" + UUID.nameUUIDFromBytes(
                (ruleId + ":" + tenantId + ":" + dedupDims + ":" + windowBucketMs).getBytes())
                .toString();
        return new Alert(
                stableId, tenantId, ruleId, severity, riskScore,
                eventId == null ? List.of() : List.of(eventId),
                AlertStatus.NEW, domain);
    }
}
