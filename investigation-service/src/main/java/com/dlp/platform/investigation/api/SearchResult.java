package com.dlp.platform.investigation.api;

import com.dlp.platform.common.model.TelemetryEvent;

import java.util.List;

/** 跨源统一搜索结果（Req 9.1/9.2），单次最多 maxSearchResults 条。 */
public record SearchResult(List<TelemetryEvent> records, long total) {

    public SearchResult {
        records = records == null ? List.of() : List.copyOf(records);
    }
}
