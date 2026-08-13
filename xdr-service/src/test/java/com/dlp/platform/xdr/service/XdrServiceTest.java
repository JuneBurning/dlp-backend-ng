package com.dlp.platform.xdr.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.InMemoryAlertStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.xdr.api.AlertQueryRequest;
import com.dlp.platform.xdr.api.CorrelateRequest;
import com.dlp.platform.xdr.api.IncidentDraft;
import com.dlp.platform.xdr.config.XdrProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * XDR 服务单元测试（Req 5.1–5.4 的边界与错误分支）。
 */
class XdrServiceTest {

    private static final String TENANT = "t1";

    private InMemoryAlertStore alertStore;
    private TenantGuard guard;
    private XdrService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        alertStore = new InMemoryAlertStore();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new XdrService(alertStore, guard, new XdrProperties(2, 500));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private void persist(String alertId, AlertSeverity severity) {
        persist(alertId, severity, "endpoint");
    }

    private void persist(String alertId, AlertSeverity severity, String domain) {
        alertStore.persist(new Alert(alertId, TENANT, "rule-1", severity, 50, List.of("e-" + alertId), AlertStatus.NEW, domain));
    }

    @Test
    void listAlerts_invalidDomain_rejected() {
        assertThatThrownBy(() -> service.listAlerts(new AlertQueryRequest("foo", null, null, null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listAlerts_paginationOutOfRange_rejected() {
        assertThatThrownBy(() -> service.listAlerts(new AlertQueryRequest("cloud", null, null, null, null, 0, 20)))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
        assertThatThrownBy(() -> service.listAlerts(new AlertQueryRequest("cloud", null, null, null, null, 1, 101)))
                .isInstanceOf(com.dlp.platform.common.exception.ValidationException.class);
    }

    @Test
    void listAlerts_happy_returnsPage() {
        persist("a1", AlertSeverity.HIGH);
        persist("a2", AlertSeverity.LOW);
        var page = service.listAlerts(new AlertQueryRequest("endpoint", null, null, null, null, 1, 20));
        assertThat(page.getTotalCount()).isEqualTo(2);
    }

    @Test
    void listAlerts_domainFilter_applied() {
        persist("a1", AlertSeverity.HIGH, "endpoint");
        persist("a2", AlertSeverity.HIGH, "network");
        persist("a3", AlertSeverity.HIGH, "cloud");
        // 查 network 域 → 仅返回 a2
        var networkPage = service.listAlerts(new AlertQueryRequest("network", null, null, null, null, 1, 20));
        assertThat(networkPage.getTotalCount()).isEqualTo(1);
        assertThat(networkPage.getData().get(0).alertId()).isEqualTo("a2");
        assertThat(networkPage.getData().get(0).domain()).isEqualTo("network");
        // 查 cloud 域 → 仅 a3
        var cloudPage = service.listAlerts(new AlertQueryRequest("cloud", null, null, null, null, 1, 20));
        assertThat(cloudPage.getTotalCount()).isEqualTo(1);
    }

    @Test
    void correlate_tooFew_rejected() {
        assertThatThrownBy(() -> service.correlate(new CorrelateRequest(List.of("a1"))))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.BATCH_SIZE_EXCEEDED);
    }

    @Test
    void correlate_tooMany_rejected() {
        List<String> ids = java.util.stream.IntStream.range(0, 501).mapToObj(i -> "a" + i).toList();
        assertThatThrownBy(() -> service.correlate(new CorrelateRequest(ids)))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.BATCH_SIZE_EXCEEDED);
    }

    @Test
    void correlate_withMissingAlert_rejected() {
        persist("a1", AlertSeverity.HIGH);
        assertThatThrownBy(() -> service.correlate(new CorrelateRequest(List.of("a1", "missing"))))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.NOT_FOUND);
    }

    @Test
    void correlate_happy_createsDraft() {
        persist("a1", AlertSeverity.HIGH);
        persist("a2", AlertSeverity.HIGH);
        IncidentDraft draft = service.correlate(new CorrelateRequest(List.of("a1", "a2")));
        assertThat(draft.incidentId()).isNotBlank();
        assertThat(draft.alertIds()).containsExactly("a1", "a2");
        assertThat(draft.status()).isEqualTo("draft");
    }
}
