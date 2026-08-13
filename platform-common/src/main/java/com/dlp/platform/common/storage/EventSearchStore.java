package com.dlp.platform.common.storage;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.model.TelemetryEvent;

import java.util.Optional;

/**
 * 遥测/审计事件检索接缝（ES/OpenSearch 抽象，Req 3 / 9）。
 * 被 audit-service（审计查询）与 investigation-service（统一搜索）使用。
 */
public interface EventSearchStore {

    /** 按租户 + 查询条件 + 分页检索事件。 */
    Page<TelemetryEvent> search(String tenantId, EventQuery query, PageRequest page);

    /** 按 tenantId + eventId 查单条。 */
    Optional<TelemetryEvent> findById(String tenantId, String eventId);
}
