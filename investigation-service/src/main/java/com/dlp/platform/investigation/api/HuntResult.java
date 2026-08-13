package com.dlp.platform.investigation.api;

import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.model.TelemetryEvent;

import java.util.List;

/**
 * IOC 狩猎结果（Req 9.4 / design.md §3.9 图数据库 IOC 关联）。
 * 除匹配的遥测事件外，附图关联：relatedEntities（图邻居实体 id）+ graphEdges（入射边）。
 */
public record HuntResult(
        String iocType,
        String value,
        long matchedEvents,
        List<TelemetryEvent> sample,
        List<String> relatedEntities,
        List<Relationship> graphEdges
) {
    public HuntResult {
        sample = sample == null ? List.of() : List.copyOf(sample);
        relatedEntities = relatedEntities == null ? List.of() : List.copyOf(relatedEntities);
        graphEdges = graphEdges == null ? List.of() : List.copyOf(graphEdges);
    }
}
