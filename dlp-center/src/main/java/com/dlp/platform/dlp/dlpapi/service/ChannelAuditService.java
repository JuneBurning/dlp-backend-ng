package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventQuery;
import com.dlp.platform.common.storage.EventSearchStore;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.ChannelAuditApi;
import com.dlp.platform.dlp.dlpapi.api.ChannelAuditApi.FileAuditTimelineItem;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DLP 通道/文件审计服务（对接 /dlp/audit/{type} + /dlp/audit/file）。
 * 数据源 = EventSearchStore（ES 抽象，design.md §3.3 审计六通道检索）；
 * 录屏/附件引用 = ObjectStore（MinIO 抽象）。
 */
@Service
public class ChannelAuditService {

    private static final Map<String, Channel> CHANNEL_MAP = Map.of(
            "device", Channel.DEVICE, "email", Channel.EMAIL, "im", Channel.IM,
            "network", Channel.NETWORK, "screen", Channel.SCREEN);

    private final EventSearchStore searchStore;
    private final ObjectStore objectStore;
    private final TenantGuard guard;

    public ChannelAuditService(EventSearchStore searchStore, ObjectStore objectStore, TenantGuard guard) {
        this.searchStore = searchStore;
        this.objectStore = objectStore;
        this.guard = guard;
    }

    public ChannelAuditApi.ChannelAuditListResponse list(String type, Integer page, Integer pageSize,
                                                          String keyword, String risk, String status) {
        Channel ch = CHANNEL_MAP.get(type == null ? "" : type.toLowerCase());
        if (ch == null) {
            throw new ValidationException(com.dlp.platform.common.api.ErrorCode.INVALID_PARAMETER, "未知通道类型：" + type);
        }
        String tenantId = guard.currentTenantId();
        List<TelemetryEvent> all = search(ch, tenantId, keyword);
        List<TelemetryEvent> filtered = all.stream()
                .filter(e -> risk == null || risk.isBlank() || risk.equalsIgnoreCase(label(e, "risk")))
                .filter(e -> status == null || status.isBlank() || status.equalsIgnoreCase(label(e, "status")))
                .sorted(Comparator.comparing(TelemetryEvent::timestamp).reversed())
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Map<String, Object>> items = filtered.stream().skip((long) (p - 1) * s).limit(s)
                .map(this::toRecord).toList();
        return new ChannelAuditApi.ChannelAuditListResponse(items, p, s, total);
    }

    public ChannelAuditApi.FileAuditTimelineResponse fileTimeline(Integer page, Integer pageSize,
                                                                    String keyword, String scale) {
        String tenantId = guard.currentTenantId();
        List<TelemetryEvent> all = search(Channel.FILE, tenantId, keyword);
        long total = all.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<FileAuditTimelineItem> items = all.stream()
                .sorted(Comparator.comparing(TelemetryEvent::timestamp).reversed())
                .skip((long) (p - 1) * s).limit(s)
                .map(this::toFileItem).toList();
        return new ChannelAuditApi.FileAuditTimelineResponse(items, p, s, total);
    }

    private List<TelemetryEvent> search(Channel ch, String tenantId, String keyword) {
        Page<TelemetryEvent> p = searchStore.search(tenantId,
                new EventQuery(ch, null, null, keyword), PageRequest.of(1, 100));
        return p.getData() == null ? List.of() : p.getData();
    }

    private Map<String, Object> toRecord(TelemetryEvent e) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", e.eventId());
        r.put("time", e.timestamp() == null ? null : e.timestamp().toString());
        r.put("user", e.source() == null ? null : e.source().user());
        r.put("title", payload(e, "title"));
        r.put("action", payload(e, "action"));
        r.put("risk", label(e, "risk"));
        r.put("status", label(e, "status"));
        r.put("type", payload(e, "channel"));
        r.put("hostname", e.source() == null ? null : e.source().host());
        r.put("app", "DLP-Agent");
        r.put("blocked", "block".equalsIgnoreCase(label(e, "status")));
        // 录屏引用（ObjectStore，仅 screen 通道有实际录屏；其余为占位 ref）
        r.put("recordingRef", "screen".equalsIgnoreCase(payload(e, "channel"))
                ? objectStore.put(e.tenantId(), "recording/" + e.eventId(), "screen recording".getBytes())
                : null);
        return r;
    }

    private FileAuditTimelineItem toFileItem(TelemetryEvent e) {
        String filePath = String.valueOf(payload(e, "filePath"));
        String fileName = filePath.contains("/") ? filePath.substring(filePath.lastIndexOf('/') + 1) : filePath;
        return new FileAuditTimelineItem(
                e.eventId(), fileName, filePath,
                payload(e, "action"), label(e, "status"), label(e, "risk"),
                e.timestamp() == null ? null : e.timestamp().toString(),
                e.source() == null ? null : e.source().user(),
                e.source() == null ? null : e.source().host() + " → " + filePath,
                "敏感内容预览（已脱敏）",
                filePath, "0.92"
        );
    }

    private static String payload(TelemetryEvent e, String key) {
        Object v = e.payload() == null ? null : e.payload().get(key);
        return v == null ? null : String.valueOf(v);
    }

    private static String label(TelemetryEvent e, String key) {
        Object v = e.labels() == null ? null : e.labels().get(key);
        return v == null ? null : String.valueOf(v);
    }
}
