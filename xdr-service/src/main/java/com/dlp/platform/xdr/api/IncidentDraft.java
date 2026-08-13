package com.dlp.platform.xdr.api;

import java.time.Instant;
import java.util.List;

/** 关联事件草稿（Req 5.3）：含所提交全部告警标识与草稿状态。 */
public record IncidentDraft(String incidentId, List<String> alertIds, String status, Instant createdAt) {

    public IncidentDraft {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        alertIds = alertIds == null ? List.of() : List.copyOf(alertIds);
    }
}
