package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;
import java.util.Map;

/**
 * DLP 通道/文件审计 DTO（对接 apps/web-antd/src/api/dlp/{channel-audit,file-audit}.ts）。
 * 通道审计记录为开放映射（[key:string]:unknown），故用 Map。
 * 数据源 = EventSearchStore（ES 抽象，design.md §3.3 审计六通道）；录屏引用 = ObjectStore。
 */
public final class ChannelAuditApi {

    private ChannelAuditApi() {
    }

    public record ChannelAuditListResponse(
            List<Map<String, Object>> items,
            int page,
            int pageSize,
            long total
    ) {
    }

    public record FileAuditTimelineItem(
            String id,
            String fileName,
            String filePath,
            String operation,
            String result,
            String risk,
            String time,
            String user,
            String chain,
            String preview,
            String pathHint,
            String similarity
    ) {
    }

    public record FileAuditTimelineResponse(
            List<FileAuditTimelineItem> items,
            int page,
            int pageSize,
            long total
    ) {
    }
}
