package com.dlp.platform.dlp.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.storage.InMemoryAlertStore;
import com.dlp.platform.common.storage.InMemoryGraphStore;
import com.dlp.platform.common.storage.LineageGraph;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.api.BatchHandleRequest;
import com.dlp.platform.dlp.api.BatchResult;
import com.dlp.platform.dlp.api.EventQueryRequest;
import com.dlp.platform.dlp.api.HandleEventRequest;
import com.dlp.platform.dlp.api.HandleResult;
import com.dlp.platform.dlp.api.RiskScore;
import com.dlp.platform.dlp.api.ScanRequest;
import com.dlp.platform.dlp.api.ScanResult;
import com.dlp.platform.dlp.config.DlpProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * DLP 服务单元测试（Req 4.1–4.12 的边界与错误分支）。
 */
class DlpServiceTest {

    private static final String TENANT = "t1";

    private InMemoryAlertStore alertStore;
    private InMemoryGraphStore graphStore;
    private TenantGuard guard;
    private DlpService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        alertStore = new InMemoryAlertStore();
        graphStore = new InMemoryGraphStore();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new DlpService(alertStore, graphStore, guard, new DlpProperties(500, 5));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    /** 持久化告警：以 eventId 作为 alertId（DLP 事件 id 即告警 id）。 */
    private void persistAlert(String eventId, String ruleId, double score, AlertStatus status) {
        alertStore.persist(new Alert(eventId, TENANT, ruleId,
                AlertSeverity.MEDIUM, score, List.of(eventId), status, "endpoint"));
    }

    @Test
    void listEvents_invalidPagination_rejected() {
        assertThatThrownBy(() -> service.listEvents(new EventQueryRequest(null, null, null, null, 0, 20)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.listEvents(new EventQueryRequest(null, null, null, null, 1, 101)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void listEvents_emptyResult_totalZero() {
        Page<Alert> page = service.listEvents(new EventQueryRequest(null, null, null, null, 1, 20));
        assertThat(page.getData()).isEmpty();
        assertThat(page.getTotalCount()).isZero();
    }

    @Test
    void listEvents_happy_returnsPage() {
        persistAlert("e1", "r1", 50, AlertStatus.NEW);
        persistAlert("e2", "r1", 70, AlertStatus.NEW);
        Page<Alert> page = service.listEvents(new EventQueryRequest(null, null, null, null, 1, 20));
        assertThat(page.getData()).hasSize(2);
        assertThat(page.getTotalCount()).isEqualTo(2);
    }

    @Test
    void handleEvent_unsupportedAction_rejected() {
        assertThatThrownBy(() -> service.handleEvent("e1", new HandleEventRequest("escalate", "op")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void handleEvent_eventNotFound_rejected() {
        assertThatThrownBy(() -> service.handleEvent("missing", new HandleEventRequest("close", "op")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void handleEvent_happy_updatesStatus() {
        persistAlert("e1", "r1", 50, AlertStatus.NEW);
        HandleResult result = service.handleEvent("e1", new HandleEventRequest("close", "op1"));
        assertThat(result.status()).isEqualTo("closed");
        assertThat(result.operator()).isEqualTo("op1");
    }

    @Test
    void batchHandle_overLimit_rejected() {
        service = new DlpService(alertStore, graphStore, guard, new DlpProperties(2, 5));
        List<String> ids = List.of("e1", "e2", "e3");
        assertThatThrownBy(() -> service.batchHandle(new BatchHandleRequest(ids, "close")))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.BATCH_SIZE_EXCEEDED);
    }

    @Test
    void batchHandle_partialSuccess_reportsFailures() {
        persistAlert("e1", "r1", 50, AlertStatus.NEW);
        persistAlert("e2", "r1", 50, AlertStatus.NEW);
        // e3 不存在
        BatchResult result = service.batchHandle(new BatchHandleRequest(List.of("e1", "e2", "e3"), "close"));
        assertThat(result.successCount()).isEqualTo(2);
        assertThat(result.failureCount()).isEqualTo(1);
        assertThat(result.failures()).extracting(BatchResult.BatchFailure::eventId)
                .contains("e3");
        assertThat(result.failures().get(0).reason()).contains("事件不存在");
    }

    @Test
    void getRiskScore_eventNotFound_rejected() {
        assertThatThrownBy(() -> service.getRiskScore("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void getRiskScore_clampedTo0_100() {
        persistAlert("e1", "r1", 150, AlertStatus.NEW);   // 超 100 → 截断到 100
        persistAlert("e2", "r1", -10, AlertStatus.NEW);    // 低于 0 → 截断到 0
        assertThat(service.getRiskScore("e1").score()).isEqualTo(100.0);
        assertThat(service.getRiskScore("e2").score()).isEqualTo(0.0);
    }

    @Test
    void getDataLineage_cappedAtMaxDepth5() {
        // 构造 a→b→c→d→e→f→g 血缘链（深度 6），maxDepth=5 → 截断
        String[] chain = {"a", "b", "c", "d", "e", "f", "g"};
        for (int i = 0; i < chain.length - 1; i++) {
            graphStore.addRelationship(new Relationship(chain[i], chain[i + 1], TENANT, RelType.DERIVE, 1.0, Instant.now()));
        }
        LineageGraph graph = service.getDataLineage("a");
        assertThat(graph.nodes()).hasSize(6);   // a..f
        assertThat(graph.edges()).hasSize(5);
        assertThat(graph.depth()).isEqualTo(5);
        assertThat(graph.truncated()).isTrue();
    }

    @Test
    void getDataLineage_blankAsset_rejected() {
        assertThatThrownBy(() -> service.getDataLineage(""))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
    }

    @Test
    void scanSensitiveData_countsPatternHits() {
        ScanResult result = service.scanSensitiveData(new ScanRequest("my SSN is 123 and credit card", List.of("SSN", "credit", "passport")));
        assertThat(result.status()).isEqualTo("completed");
        assertThat(result.hitCount()).isEqualTo(2);  // SSN + credit
    }

    @Test
    void scanSensitiveData_blankTarget_rejected() {
        assertThatThrownBy(() -> service.scanSensitiveData(new ScanRequest("  ", List.of("x"))))
                .isInstanceOf(ValidationException.class);
    }
}
