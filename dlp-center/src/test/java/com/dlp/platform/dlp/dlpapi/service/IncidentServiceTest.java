package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.AlertApi.Alert;
import com.dlp.platform.dlp.dlpapi.api.IncidentApi.CreateIncidentRequest;
import com.dlp.platform.dlp.dlpapi.api.IncidentApi.Incident;
import com.dlp.platform.dlp.dlpapi.api.IncidentApi.IncidentAlertsResult;
import com.dlp.platform.dlp.dlpapi.api.IncidentApi.IncidentCreateResult;
import com.dlp.platform.dlp.dlpapi.api.IncidentApi.IncidentListResult;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.IncidentAlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.IncidentAlertJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.IncidentEntity;
import com.dlp.platform.dlp.dlpapi.repository.IncidentJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 安全事件（案件）服务单元测试（JPA 仓库 + AlertService 均 mock；TenantGuard 真实）。
 */
@ExtendWith(MockitoExtension.class)
class IncidentServiceTest {

    private static final String TENANT = "t1";
    private static final String OTHER_TENANT = "t2";

    @Mock
    IncidentJpaRepository repo;
    @Mock
    IncidentAlertJpaRepository linkRepo;
    @Mock
    AlertService alertService;

    private TenantGuard guard;
    private IncidentService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req"));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new IncidentService(repo, linkRepo, alertService, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private IncidentEntity incident(String id, String severity, String status, String tenantId) {
        IncidentEntity e = new IncidentEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setTitle("incident-" + id);
        e.setSeverity(severity);
        e.setStatus(status);
        e.setAssignee("admin");
        e.setAlertCount(2);
        e.setDuration("2h");
        e.setCreatedAt(Instant.parse("2024-01-01T00:00:00Z"));
        e.setUpdatedAt(Instant.parse("2024-01-02T00:00:00Z"));
        return e;
    }

    private AlertEntity alert(String id, String severity) {
        AlertEntity a = new AlertEntity();
        a.setId(id);
        a.setTenantId(TENANT);
        a.setSeverity(severity);
        a.setTime(Instant.parse("2024-01-01T00:00:00Z"));
        return a;
    }

    @Test
    void list_filtersBySeverityAndStatus() {
        IncidentEntity i1 = incident("i1", "high", "open", TENANT);
        IncidentEntity i2 = incident("i2", "low", "closed", TENANT);
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(i1, i2));

        IncidentListResult bySev = service.list("high", null, null, 1, 20);
        assertThat(bySev.items()).hasSize(1);
        assertThat(bySev.items().get(0).id()).isEqualTo("i1");

        IncidentListResult byStatus = service.list(null, "closed", null, 1, 20);
        assertThat(byStatus.items()).hasSize(1);
        assertThat(byStatus.items().get(0).id()).isEqualTo("i2");
    }

    @Test
    void list_keywordMatchesTitleOrAssignee() {
        IncidentEntity i1 = incident("i1", "high", "open", TENANT);
        i1.setTitle("USB leakage case");
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(i1));
        IncidentListResult r = service.list(null, null, "USB", 1, 20);
        assertThat(r.items()).hasSize(1);
    }

    @Test
    void list_empty_returnsEmpty() {
        when(repo.findByTenantId(TENANT)).thenReturn(List.of());
        IncidentListResult r = service.list(null, null, null, 1, 20);
        assertThat(r.items()).isEmpty();
        assertThat(r.total()).isZero();
    }

    @Test
    void detail_notFound_throws() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void detail_crossTenant_throws() {
        when(repo.findById("x")).thenReturn(Optional.of(incident("x", "high", "open", OTHER_TENANT)));
        assertThatThrownBy(() -> service.detail("x")).isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void detail_happy_returnsDto() {
        when(repo.findById("i1")).thenReturn(Optional.of(incident("i1", "high", "open", TENANT)));
        Incident i = service.detail("i1");
        assertThat(i.id()).isEqualTo("i1");
        assertThat(i.severity()).isEqualTo("high");
        assertThat(i.status()).isEqualTo("open");
    }

    @Test
    void create_fromAlerts_aggregatesSeverityAndLinks() {
        AlertEntity a1 = alert("a1", "high");
        AlertEntity a2 = alert("a2", "critical");
        when(alertService.requireOwned("a1")).thenReturn(a1);
        when(alertService.requireOwned("a2")).thenReturn(a2);

        IncidentCreateResult r = service.create(new CreateIncidentRequest(
                List.of("a1", "a2"), "aggregated case", "medium", "desc"));

        assertThat(r.severity()).isEqualTo("critical"); // max of high+critical
        assertThat(r.status()).isEqualTo("open");
        verify(repo).save(any(IncidentEntity.class));
        verify(linkRepo, times(2)).save(any(IncidentAlertEntity.class));
    }

    @Test
    void create_fromAlerts_skipsMissingAlerts() {
        AlertEntity a1 = alert("a1", "high");
        when(alertService.requireOwned("a1")).thenReturn(a1);
        when(alertService.requireOwned("missing")).thenThrow(new NotFoundException("告警不存在：missing"));

        IncidentCreateResult r = service.create(new CreateIncidentRequest(
                List.of("a1", "missing"), "case", "medium", null));

        // Only a1 linked → alert count = 1, severity = high
        assertThat(r.severity()).isEqualTo("high");
    }

    @Test
    void create_manual_happy() {
        IncidentCreateResult r = service.create(new CreateIncidentRequest(
                List.of(), "manual case", "high", "manual desc"));

        assertThat(r.severity()).isEqualTo("high");
        assertThat(r.status()).isEqualTo("open");
        verify(repo).save(any(IncidentEntity.class));
    }

    @Test
    void create_blankTitle_rejected() {
        assertThatThrownBy(() -> service.create(new CreateIncidentRequest(null, "  ", "high", null)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void create_nullPayload_rejected() {
        assertThatThrownBy(() -> service.create(null)).isInstanceOf(ValidationException.class);
    }

    @Test
    void alerts_happy_returnsLinkedAlertDtos() {
        IncidentEntity e = incident("i1", "high", "open", TENANT);
        when(repo.findById("i1")).thenReturn(Optional.of(e));
        when(linkRepo.findByIncidentId("i1")).thenReturn(List.of(
                new IncidentAlertEntity("i1", "a1"),
                new IncidentAlertEntity("i1", "a2")));
        when(alertService.requireOwned("a1")).thenReturn(alert("a1", "high"));
        when(alertService.requireOwned("a2")).thenReturn(alert("a2", "medium"));
        when(alertService.toDto(any())).thenReturn(
                new Alert("a1", "high", "t", "u", "h", "s", "2024-01-01T00:00:00Z", "new", null, null, null, null, null, null),
                new Alert("a2", "medium", "t", "u", "h", "s", "2024-01-01T00:00:00Z", "new", null, null, null, null, null, null));

        IncidentAlertsResult result = service.alerts("i1", 1, 20);

        assertThat(result.items()).hasSize(2);
        assertThat(result.total()).isEqualTo(2);
    }

    @Test
    void alerts_crossTenant_throws() {
        when(repo.findById("x")).thenReturn(Optional.of(incident("x", "high", "open", OTHER_TENANT)));
        assertThatThrownBy(() -> service.alerts("x", 1, 20)).isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void assign_happy_updatesAssigneeAndTransitionsStatus() {
        IncidentEntity e = incident("i1", "high", "open", TENANT);
        when(repo.findById("i1")).thenReturn(Optional.of(e));

        var r = service.assign("i1", "bob");

        assertThat(r).containsEntry("success", true);
        assertThat(e.getAssignee()).isEqualTo("bob");
        assertThat(e.getStatus()).isEqualTo("investigating"); // open → investigating on assign
        verify(repo).save(e);
    }

    @Test
    void assign_onNonOpenStatus_keepsStatus() {
        IncidentEntity e = incident("i1", "high", "investigating", TENANT);
        when(repo.findById("i1")).thenReturn(Optional.of(e));
        service.assign("i1", "bob");
        assertThat(e.getStatus()).isEqualTo("investigating");
    }

    @Test
    void updateStatus_happy_setsStatus() {
        IncidentEntity e = incident("i1", "high", "open", TENANT);
        when(repo.findById("i1")).thenReturn(Optional.of(e));
        var r = service.updateStatus("i1", "closed");
        assertThat(r).containsEntry("success", true);
        assertThat(e.getStatus()).isEqualTo("closed");
        verify(repo).save(e);
    }

    @Test
    void updateStatus_notFound_throws() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateStatus("missing", "closed")).isInstanceOf(NotFoundException.class);
    }
}
