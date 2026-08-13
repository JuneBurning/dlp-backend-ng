package com.dlp.platform.audit.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.audit.api.AuditQueryRequest;
import com.dlp.platform.audit.api.ExportAck;
import com.dlp.platform.audit.api.ExportRequest;
import com.dlp.platform.audit.api.ScreenRecordingRef;
import com.dlp.platform.audit.config.AuditProperties;
import com.dlp.platform.audit.repository.ExportJobStore;
import com.dlp.platform.audit.repository.InMemoryExportJobStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 审计服务单元测试（Req 3.1–3.6 的边界与错误分支）。
 */
class AuditServiceTest {

    private static final String TENANT = "t1";

    private InMemoryEventStore eventStore;
    private InMemoryObjectStore objectStore;
    private TenantGuard guard;
    private ExportJobStore exportJobStore;
    private AuditService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        eventStore = new InMemoryEventStore();
        objectStore = new InMemoryObjectStore();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        exportJobStore = new InMemoryExportJobStore();
        service = new AuditService(eventStore, objectStore, guard, new AuditProperties(100000), exportJobStore);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private void persist(Channel channel, String eventId, Map<String, Object> payload) {
        eventStore.persist(new TelemetryEvent(eventId, TENANT, channel, Instant.now(),
                new TelemetryEvent.EventSource("a1", "h1", "u1", "10.0.0.1"), payload, Map.of()));
    }

    @Test
    void query_invalidChannel_rejected() {
        // cloud 是合法 Channel 但非六大审计通道
        assertThatThrownBy(() -> service.query(new AuditQueryRequest("cloud", null, null, null, null, null)))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.INVALID_PARAMETER);
        // 未知通道
        assertThatThrownBy(() -> service.query(new AuditQueryRequest("foo", null, null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void query_timeRangeReversed_rejected() {
        Instant now = Instant.now();
        assertThatThrownBy(() -> service.query(new AuditQueryRequest("file", now, now.minusSeconds(60), null, null, null)))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.INVALID_TIME_RANGE);
    }

    @Test
    void query_paginationOutOfRange_rejected() {
        assertThatThrownBy(() -> service.query(new AuditQueryRequest("file", null, null, null, 0, 20)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.query(new AuditQueryRequest("file", null, null, null, 1, 101)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void query_happy_returnsPageWithTotals() {
        persist(Channel.FILE, "e1", Map.of("filePath", "/a"));
        persist(Channel.FILE, "e2", Map.of("filePath", "/b"));
        persist(Channel.FILE, "e3", Map.of("filePath", "/c"));
        Page<TelemetryEvent> page = service.query(new AuditQueryRequest("file", null, null, null, 1, 2));
        assertThat(page.getData()).hasSize(2);
        assertThat(page.getTotalCount()).isEqualTo(3);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    @Test
    void query_emptyResult_totalZero() {
        Page<TelemetryEvent> page = service.query(new AuditQueryRequest("email", null, null, null, 1, 20));
        assertThat(page.getData()).isEmpty();
        assertThat(page.getTotalCount()).isZero();
        assertThat(page.getTotalPages()).isZero();
    }

    @Test
    void getScreenRecording_eventNotFound_rejected() {
        assertThatThrownBy(() -> service.getScreenRecording("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void getScreenRecording_notScreenChannel_rejected() {
        persist(Channel.FILE, "e1", Map.of("recordingRef", "ref1"));
        assertThatThrownBy(() -> service.getScreenRecording("e1")).isInstanceOf(ValidationException.class);
    }

    @Test
    void getScreenRecording_objectUnavailable_rejected() {
        persist(Channel.SCREEN, "e1", Map.of("recordingRef", "t1/rec1"));
        assertThatThrownBy(() -> service.getScreenRecording("e1")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void getScreenRecording_happy_returnsRef() {
        objectStore.put(TENANT, "rec1", new byte[]{1, 2, 3});
        persist(Channel.SCREEN, "e1", Map.of("recordingRef", TENANT + "/rec1"));
        ScreenRecordingRef ref = service.getScreenRecording("e1");
        assertThat(ref.objectRef()).isEqualTo(TENANT + "/rec1");
        assertThat(ref.eventId()).isEqualTo("e1");
    }

    @Test
    void export_oversize_rejected() {
        service = new AuditService(eventStore, objectStore, guard, new AuditProperties(2), exportJobStore);
        persist(Channel.FILE, "e1", Map.of("x", 1));
        persist(Channel.FILE, "e2", Map.of("x", 2));
        persist(Channel.FILE, "e3", Map.of("x", 3));
        assertThatThrownBy(() -> service.export(new ExportRequest("file", null, null, null)))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.BATCH_OVERSIZE);
    }

    @Test
    void export_happy_returnsJobId() {
        persist(Channel.FILE, "e1", Map.of("x", 1));
        ExportAck ack = service.export(new ExportRequest("file", null, null, null));
        assertThat(ack.jobId()).isNotBlank();
        assertThat(ack.matchedCount()).isEqualTo(1);
        assertThat(ack.status()).isEqualTo("pending");
    }
}
