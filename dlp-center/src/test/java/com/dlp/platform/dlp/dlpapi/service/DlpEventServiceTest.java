package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.InMemoryAlertStore;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.storage.InMemoryVectorStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DlpEventApi.DlpBatchActionPayload;
import com.dlp.platform.dlp.dlpapi.api.DlpEventApi.DlpEventBatchPayload;
import com.dlp.platform.dlp.dlpapi.api.DlpEventApi.DlpEventActionPayload;
import com.dlp.platform.dlp.dlpapi.api.DlpEventApi.DlpEventClosePayload;
import com.dlp.platform.dlp.dlpapi.api.DlpEventApi.DlpEventListResponse;
import com.dlp.platform.dlp.dlpapi.api.DlpEventApi.DlpAiEvidenceRecommendationPayload;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * DLP 事件服务单元测试（ingest/query/handle/tenant isolation）。
 * 纯单元：真 in-mem AlertStore/ObjectStore/VectorStore + TenantGuard + ObjectMapper。
 */
class DlpEventServiceTest {

    private static final String TENANT = "t-event";

    private InMemoryAlertStore alertStore;
    private InMemoryObjectStore objectStore;
    private InMemoryVectorStore vectorStore;
    private TenantGuard guard;
    private DlpEventService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        alertStore = new InMemoryAlertStore();
        objectStore = new InMemoryObjectStore();
        vectorStore = new InMemoryVectorStore();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new DlpEventService(alertStore, objectStore, vectorStore, guard, new ObjectMapper());
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private void persist(String id, String ruleId, AlertSeverity sev, double score, AlertStatus status, String channel) {
        alertStore.persist(new Alert(id, TENANT, ruleId, sev, score, List.of(id), status, channel));
    }

    // ---- list ----

    @Test
    void list_empty_totalZero() {
        DlpEventListResponse r = service.list(1, 20, null, null, null, null);
        assertThat(r.total()).isZero();
        assertThat(r.items()).isEmpty();
    }

    @Test
    void list_happy_returnsPage() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");
        persist("e-002", "p-1", AlertSeverity.MEDIUM, 50, AlertStatus.NEW, "im");

        DlpEventListResponse r = service.list(1, 20, null, null, null, null);

        assertThat(r.total()).isEqualTo(2);
        assertThat(r.items()).hasSize(2);
    }

    @Test
    void list_filtersBySeverity() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");
        persist("e-002", "p-1", AlertSeverity.LOW, 22, AlertStatus.NEW, "im");

        DlpEventListResponse r = service.list(1, 20, null, "high", null, null);

        assertThat(r.total()).isEqualTo(1);
        assertThat(r.items().get(0).id()).isEqualTo("e-001");
    }

    @Test
    void list_filtersByStatus() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");
        persist("e-002", "p-1", AlertSeverity.HIGH, 78, AlertStatus.CLOSED, "email");

        DlpEventListResponse r = service.list(1, 20, null, null, "closed", null);

        assertThat(r.total()).isEqualTo(1);
        assertThat(r.items().get(0).id()).isEqualTo("e-002");
    }

    @Test
    void list_filtersByChannel() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");
        persist("e-002", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "im");

        DlpEventListResponse r = service.list(1, 20, null, null, null, "email");

        assertThat(r.total()).isEqualTo(1);
    }

    @Test
    void list_usesContextTenantId_isolatesTenant() {
        // 不同租户的告警不应出现
        alertStore.persist(new Alert("e-other", "other", "p-1", AlertSeverity.HIGH, 78,
                List.of("e-other"), AlertStatus.NEW, "email"));
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");

        DlpEventListResponse r = service.list(1, 20, null, null, null, null);

        assertThat(r.total()).isEqualTo(1);
        assertThat(r.items().get(0).id()).isEqualTo("e-001");
    }

    // ---- detail ----

    @Test
    void detail_found() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");

        assertThat(service.detail("e-001")).isNotNull();
    }

    @Test
    void detail_notFound_returnsNull() {
        assertThat(service.detail("missing")).isNull();
    }

    // ---- update ----

    @Test
    void update_nullAction_rejected() {
        assertThatThrownBy(() -> service.update("e-001", new DlpEventActionPayload(null, "op")))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void update_happy_closesEvent() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");

        var r = service.update("e-001", new DlpEventActionPayload("close", "op1"));

        assertThat(r.get("success")).isEqualTo(true);
        assertThat(alertStore.findById(TENANT, "e-001").orElseThrow().status()).isEqualTo(AlertStatus.CLOSED);
    }

    @Test
    void update_notFound_returnsSuccessFalse() {
        var r = service.update("missing", new DlpEventActionPayload("close", "op1"));
        assertThat(r.get("success")).isEqualTo(false);
    }

    @Test
    void update_unknownAction_rejected() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");

        assertThatThrownBy(() -> service.update("e-001", new DlpEventActionPayload("escalate", "op")))
                .isInstanceOf(ValidationException.class);
    }

    // ---- batch ----

    @Test
    void batch_nullIds_rejected() {
        assertThatThrownBy(() -> service.batch(new DlpEventBatchPayload("close", null, null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void batch_happy_countsSuccess() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");
        persist("e-002", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");

        var r = service.batch(new DlpEventBatchPayload("close", null, List.of("e-001", "e-002", "missing")));

        assertThat(r.get("count")).isEqualTo(2);
        assertThat(r.get("success")).isEqualTo(true);
    }

    @Test
    void batchAction_partialFailed_reportsFailedIds() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");

        var r = service.batchAction(new DlpBatchActionPayload("close", null, List.of("e-001", "missing"), null));

        assertThat(r.succeededCount()).isEqualTo(1);
        assertThat(r.failedCount()).isEqualTo(1);
        assertThat(r.failedIds()).containsExactly("missing");
    }

    // ---- workbench ----

    @Test
    void workbench_notFound_rejected() {
        assertThatThrownBy(() -> service.workbench("missing"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void workbench_happy_returnsEvidence() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");

        var wb = service.workbench("e-001");

        assertThat(wb.eventId()).isEqualTo("e-001");
        assertThat(wb.evidence()).hasSize(2);
        assertThat(wb.evidence().get(0).detail()).contains("e-001");
        assertThat(objectStore.count()).isGreaterThan(0);
    }

    // ---- close ----

    @Test
    void close_nullResolution_rejected() {
        assertThatThrownBy(() -> service.close("e-001", new DlpEventClosePayload(null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void close_blankResolution_rejected() {
        assertThatThrownBy(() -> service.close("e-001", new DlpEventClosePayload("  ")))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void close_happy() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");

        var r = service.close("e-001", new DlpEventClosePayload("误报"));

        assertThat(r.success()).isTrue();
        assertThat(alertStore.findById(TENANT, "e-001").orElseThrow().status()).isEqualTo(AlertStatus.CLOSED);
    }

    @Test
    void close_notFound_returnsSuccessFalse() {
        var r = service.close("missing", new DlpEventClosePayload("误报"));
        assertThat(r.success()).isFalse();
    }

    // ---- aiEvidenceAnalysis ----

    @Test
    void aiEvidenceAnalysis_notFound_rejected() {
        assertThatThrownBy(() -> service.aiEvidenceAnalysis("missing"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void aiEvidenceAnalysis_happy_withNoSimilarHits() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");

        var r = service.aiEvidenceAnalysis("e-001");

        assertThat(r.eventId()).isEqualTo("e-001");
        // 78 → suspicious / needs_investigation
        assertThat(r.verdict()).isEqualTo("suspicious");
        assertThat(r.recommendedDecision()).isEqualTo("needs_investigation");
        assertThat(r.confidence()).isGreaterThanOrEqualTo(0.6);
    }

    @Test
    void aiEvidenceAnalysis_highRisk_malicious() {
        persist("e-001", "p-1", AlertSeverity.CRITICAL, 92, AlertStatus.NEW, "email");

        var r = service.aiEvidenceAnalysis("e-001");

        assertThat(r.verdict()).isEqualTo("malicious");
        assertThat(r.recommendedDecision()).isEqualTo("threat");
    }

    @Test
    void aiEvidenceAnalysis_withVectorHits_increasesConfidence() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");
        // 预置 3 条向量，search 应返回 3 条
        vectorStore.upsert(TENANT, "v-1", new float[]{1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f}, java.util.Map.of());
        vectorStore.upsert(TENANT, "v-2", new float[]{0f, 1f, 0f, 0f, 0f, 0f, 0f, 0f}, java.util.Map.of());
        vectorStore.upsert(TENANT, "v-3", new float[]{0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f}, java.util.Map.of());

        var r = service.aiEvidenceAnalysis("e-001");

        assertThat(r.confidence()).isGreaterThan(0.6);
    }

    // ---- aiEvidenceRecommendation ----

    @Test
    void aiEvidenceRecommendation_notFound_rejected() {
        assertThatThrownBy(() -> service.aiEvidenceRecommendation("missing",
                new DlpAiEvidenceRecommendationPayload(null, null, null, null, null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void aiEvidenceRecommendation_happy_persistsToObjectStore() {
        persist("e-001", "p-1", AlertSeverity.HIGH, 78, AlertStatus.NEW, "email");

        var r = service.aiEvidenceRecommendation("e-001",
                new DlpAiEvidenceRecommendationPayload("block", "leak", null, null, null, "备注"));

        assertThat(r.get("success")).isEqualTo(true);
        assertThat(objectStore.count()).isGreaterThan(0);
    }
}
