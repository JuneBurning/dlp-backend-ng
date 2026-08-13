package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventQuery;
import com.dlp.platform.common.storage.EventSearchStore;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.ChannelAuditApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ChannelAuditService 单元测试（通道审计列表/过滤/录屏引用 + 文件审计时间线）。
 * EventSearchStore 无内存实现 → mock；ObjectStore 用真实 InMemoryObjectStore。
 */
@ExtendWith(MockitoExtension.class)
class ChannelAuditServiceTest {

    private static final String TENANT = "t1";

    @Mock
    private EventSearchStore searchStore;

    private ObjectStore objectStore;
    private TenantGuard guard;
    private ChannelAuditService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req-1"));
        objectStore = new InMemoryObjectStore();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new ChannelAuditService(searchStore, objectStore, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private TelemetryEvent event(String id, Channel ch, String user, String host,
                                 Map<String, Object> payload, Map<String, String> labels) {
        return new TelemetryEvent(id, TENANT, ch, Instant.parse("2026-07-25T08:00:00Z"),
                new TelemetryEvent.EventSource("ag-1", host, user, "10.0.0.1"),
                payload, labels);
    }

    @Test
    void list_unknownChannelType_rejected() {
        assertThatThrownBy(() -> service.list("foo", 1, 20, null, null, null))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void list_emptyResult_totalZero() {
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(Page.empty(PageRequest.of(1, 100)));
        ChannelAuditApi.ChannelAuditListResponse r =
                service.list("device", 1, 20, null, null, null);
        assertThat(r.items()).isEmpty();
        assertThat(r.total()).isZero();
        assertThat(r.page()).isEqualTo(1);
    }

    @Test
    void list_happy_returnsPage() {
        TelemetryEvent e1 = event("e1", Channel.DEVICE, "alice", "host-1",
                Map.of("title", "USB", "action", "copy", "channel", "device"),
                Map.of("risk", "high", "status", "block"));
        TelemetryEvent e2 = event("e2", Channel.DEVICE, "bob", "host-2",
                Map.of("title", "Print", "action", "print", "channel", "device"),
                Map.of("risk", "low", "status", "allow"));
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(new Page<>(List.of(e1, e2), 2, 1, 100, 1));
        ChannelAuditApi.ChannelAuditListResponse r =
                service.list("device", 1, 2, null, null, null);
        assertThat(r.items()).hasSize(2);
        assertThat(r.total()).isEqualTo(2);
        assertThat(r.page()).isEqualTo(1);
        assertThat(r.pageSize()).isEqualTo(2);
    }

    @Test
    void list_filterByRisk_returnsOnlyMatching() {
        TelemetryEvent e1 = event("e1", Channel.DEVICE, "alice", "host-1",
                Map.of("channel", "device"), Map.of("risk", "high", "status", "block"));
        TelemetryEvent e2 = event("e2", Channel.DEVICE, "bob", "host-2",
                Map.of("channel", "device"), Map.of("risk", "low", "status", "allow"));
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(new Page<>(List.of(e1, e2), 2, 1, 100, 1));
        ChannelAuditApi.ChannelAuditListResponse r =
                service.list("device", 1, 20, null, "high", null);
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).get("id")).isEqualTo("e1");
        assertThat(r.total()).isEqualTo(1);
    }

    @Test
    void list_filterByStatus_returnsOnlyMatching() {
        TelemetryEvent e1 = event("e1", Channel.DEVICE, "alice", "host-1",
                Map.of("channel", "device"), Map.of("risk", "high", "status", "block"));
        TelemetryEvent e2 = event("e2", Channel.DEVICE, "bob", "host-2",
                Map.of("channel", "device"), Map.of("risk", "low", "status", "allow"));
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(new Page<>(List.of(e1, e2), 2, 1, 100, 1));
        ChannelAuditApi.ChannelAuditListResponse r =
                service.list("device", 1, 20, null, null, "block");
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).get("id")).isEqualTo("e1");
    }

    @Test
    void list_screenChannel_setsRecordingRef() {
        TelemetryEvent e = event("e1", Channel.SCREEN, "alice", "host-1",
                Map.of("channel", "screen"), Map.of("risk", "high", "status", "block"));
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(new Page<>(List.of(e), 1, 1, 100, 1));
        ChannelAuditApi.ChannelAuditListResponse r =
                service.list("screen", 1, 20, null, null, null);
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).get("recordingRef"))
                .asString().contains("recording");
    }

    @Test
    void list_nonScreenChannel_recordingRefNull() {
        TelemetryEvent e = event("e1", Channel.EMAIL, "alice", "host-1",
                Map.of("channel", "email"), Map.of("risk", "high", "status", "block"));
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(new Page<>(List.of(e), 1, 1, 100, 1));
        ChannelAuditApi.ChannelAuditListResponse r =
                service.list("email", 1, 20, null, null, null);
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).get("recordingRef")).isNull();
    }

    @Test
    void list_blockedStatus_setsBlockedFlag() {
        TelemetryEvent e = event("e1", Channel.DEVICE, "alice", "host-1",
                Map.of("channel", "device"), Map.of("risk", "high", "status", "block"));
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(new Page<>(List.of(e), 1, 1, 100, 1));
        ChannelAuditApi.ChannelAuditListResponse r =
                service.list("device", 1, 20, null, null, "block");
        assertThat(r.items().get(0).get("blocked")).isEqualTo(true);
    }

    @Test
    void list_usesCurrentTenantId_whenQuerying() {
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(Page.empty(PageRequest.of(1, 100)));
        service.list("device", 1, 20, null, null, null);
        verify(searchStore).search(eq(TENANT), any(EventQuery.class), any(PageRequest.class));
    }

    @Test
    void fileTimeline_happy_extractsFileNameFromPath() {
        TelemetryEvent e = event("f1", Channel.FILE, "alice", "host-1",
                Map.of("filePath", "/docs/report.xlsx", "action", "write"),
                Map.of("status", "block", "risk", "high"));
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(new Page<>(List.of(e), 1, 1, 100, 1));
        ChannelAuditApi.FileAuditTimelineResponse r =
                service.fileTimeline(1, 20, null, null);
        assertThat(r.items()).hasSize(1);
        ChannelAuditApi.FileAuditTimelineItem item = r.items().get(0);
        assertThat(item.id()).isEqualTo("f1");
        assertThat(item.fileName()).isEqualTo("report.xlsx");
        assertThat(item.filePath()).isEqualTo("/docs/report.xlsx");
        assertThat(r.total()).isEqualTo(1);
    }

    @Test
    void fileTimeline_emptyResult_totalZero() {
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(Page.empty(PageRequest.of(1, 100)));
        ChannelAuditApi.FileAuditTimelineResponse r =
                service.fileTimeline(1, 20, null, null);
        assertThat(r.items()).isEmpty();
        assertThat(r.total()).isZero();
    }

    @Test
    void fileTimeline_defaultPagination_whenParamsNull() {
        TelemetryEvent e = event("f1", Channel.FILE, "alice", "host-1",
                Map.of("filePath", "plain.txt", "action", "read"),
                Map.of("status", "allow", "risk", "low"));
        when(searchStore.search(eq(TENANT), any(EventQuery.class), any(PageRequest.class)))
                .thenReturn(new Page<>(List.of(e), 1, 1, 100, 1));
        ChannelAuditApi.FileAuditTimelineResponse r =
                service.fileTimeline(null, null, null, null);
        assertThat(r.page()).isEqualTo(1);
        assertThat(r.items()).hasSize(1);
        // total=1 → 默认 pageSize = max(1, total) = 1
        assertThat(r.pageSize()).isEqualTo(1);
    }
}
