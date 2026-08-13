package com.dlp.platform.common.model;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.ValidationException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * 由一个或多个告警关联而成的事件。状态存于 PG，关联 ES/图（设计文档 §Data Models）。
 */
public record Incident(
        String incidentId,
        String tenantId,
        List<String> alertIds,
        String assignee,
        List<String> playbookRuns,
        List<TimelineItem> timeline
) {

    public Incident {
        if (incidentId == null || incidentId.isBlank()) {
            incidentId = UUID.randomUUID().toString();
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw new ValidationException(ErrorCode.TENANT_ID_MISSING, "Incident 缺失 tenantId");
        }
        alertIds = alertIds == null ? List.of() : List.copyOf(alertIds);
        playbookRuns = playbookRuns == null ? List.of() : List.copyOf(playbookRuns);
        timeline = timeline == null ? List.of() : List.copyOf(timeline);
    }

    public record TimelineItem(Instant timestamp, String type, String content) {
        public TimelineItem {
            if (timestamp == null) {
                timestamp = Instant.now();
            }
        }
    }
}
