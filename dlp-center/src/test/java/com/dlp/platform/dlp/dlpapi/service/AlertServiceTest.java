package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.AlertApi.Alert;
import com.dlp.platform.dlp.dlpapi.api.AlertApi.AlertListResult;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.AlertTimelineEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertTimelineJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 告警队列服务单元测试（JPA 仓库 mock；TenantGuard/JsonSupport 真实）。
 */
@ExtendWith(MockitoExtension.class)
class AlertServiceTest {

    private static final String TENANT = "t1";
    private static final String OTHER_TENANT = "t2";

    @Mock
    AlertJpaRepository repo;
    @Mock
    AlertTimelineJpaRepository timelineRepo;

    private TenantGuard guard;
    private JsonSupport json;
    private AlertService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req"));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        json = new JsonSupport(new ObjectMapper());
        service = new AlertService(repo, timelineRepo, guard, json);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AlertEntity entity(String id, String severity, String status, String tenantId) {
        AlertEntity e = new AlertEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setSeverity(severity);
        e.setTitle("title-" + id);
        e.setUserAccount("user-" + id);
        e.setHostname("host-" + id);
        e.setSource("endpoint");
        e.setTime(Instant.parse("2024-01-02T00:00:00Z"));
        e.setStatus(status);
        e.setRuleId("rule-1");
        e.setRuleName("rule-name");
        e.setCreatedAt(Instant.parse("2024-01-02T00:00:01Z"));
        e.setUpdatedAt(Instant.parse("2024-01-02T00:00:01Z"));
        return e;
    }

    @Test
    void list_empty_returnsEmptyPage() {
        when(repo.findByTenantId(TENANT)).thenReturn(List.of());
        AlertListResult r = service.list(null, null, null, null, null, 1, 20);
        assertThat(r.items()).isEmpty();
        assertThat(r.total()).isZero();
    }

    @Test
    void list_filtersBySeverityAndKeyword() {
        AlertEntity a1 = entity("a1", "critical", "new", TENANT);
        AlertEntity a2 = entity("a2", "medium", "new", TENANT);
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(a1, a2));

        AlertListResult bySev = service.list("critical", null, null, null, null, 1, 20);
        assertThat(bySev.items()).hasSize(1);
        assertThat(bySev.items().get(0).id()).isEqualTo("a1");

        AlertListResult byKw = service.list(null, null, "title-a2", null, null, 1, 20);
        assertThat(byKw.items()).hasSize(1);
        assertThat(byKw.items().get(0).id()).isEqualTo("a2");
    }

    @Test
    void list_paginatesAndReportsTotal() {
        AlertEntity a1 = entity("a1", "medium", "new", TENANT);
        AlertEntity a2 = entity("a2", "medium", "new", TENANT);
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(a1, a2));

        AlertListResult page = service.list(null, null, null, null, null, 1, 1);
        assertThat(page.items()).hasSize(1);
        assertThat(page.total()).isEqualTo(2);
    }

    @Test
    void detail_notFound_throws() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.detail("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void detail_crossTenant_throws() {
        when(repo.findById("x")).thenReturn(Optional.of(entity("x", "high", "new", OTHER_TENANT)));
        assertThatThrownBy(() -> service.detail("x")).isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void detail_happy_returnsDto() {
        when(repo.findById("a1")).thenReturn(Optional.of(entity("a1", "high", "new", TENANT)));
        Alert a = service.detail("a1");
        assertThat(a.id()).isEqualTo("a1");
        assertThat(a.severity()).isEqualTo("high");
        assertThat(a.status()).isEqualTo("new");
    }

    @Test
    void updateStatus_happy_setsStatusAndWritesTimeline() {
        AlertEntity e = entity("a1", "high", "new", TENANT);
        when(repo.findById("a1")).thenReturn(Optional.of(e));
        when(repo.save(any())).thenReturn(e);

        var r = service.updateStatus("a1", "investigating");

        assertThat(r).containsEntry("status", "investigating").containsEntry("success", true);
        assertThat(e.getStatus()).isEqualTo("investigating");
        verify(repo).save(e);
        verify(timelineRepo).save(any(AlertTimelineEntity.class));
    }

    @Test
    void updateStatus_closed_setsClosedAt() {
        AlertEntity e = entity("a1", "high", "new", TENANT);
        when(repo.findById("a1")).thenReturn(Optional.of(e));
        service.updateStatus("a1", "closed");
        assertThat(e.getStatus()).isEqualTo("closed");
        assertThat(e.getClosedAt()).isNotNull();
    }

    @Test
    void updateStatus_notFound_throws() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateStatus("missing", "closed"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void batch_close_savesAndWritesTimeline() {
        AlertEntity e = entity("a1", "high", "new", TENANT);
        when(repo.findById("a1")).thenReturn(Optional.of(e));

        var r = service.batch(List.of("a1"), "close");

        assertThat(r).containsEntry("success", 1).containsEntry("failed", 0);
        assertThat(e.getStatus()).isEqualTo("closed");
        assertThat(e.getClosedAt()).isNotNull();
        verify(timelineRepo).save(any(AlertTimelineEntity.class));
    }

    @Test
    void batch_investigate_updatesStatus() {
        AlertEntity e = entity("a1", "high", "new", TENANT);
        when(repo.findById("a1")).thenReturn(Optional.of(e));
        service.batch(List.of("a1"), "investigate");
        assertThat(e.getStatus()).isEqualTo("investigating");
    }

    @Test
    void batch_nullIds_rejected() {
        assertThatThrownBy(() -> service.batch(null, "close")).isInstanceOf(ValidationException.class);
    }

    @Test
    void batch_notFound_countedAsFailed() {
        when(repo.findById("missing")).thenReturn(Optional.empty());
        var r = service.batch(List.of("missing"), "close");
        assertThat(r).containsEntry("success", 0).containsEntry("failed", 1);
    }

    @Test
    void requireOwned_crossTenant_throws() {
        when(repo.findById("x")).thenReturn(Optional.of(entity("x", "high", "new", OTHER_TENANT)));
        assertThatThrownBy(() -> service.requireOwned("x")).isInstanceOf(CrossTenantAccessDeniedException.class);
    }

    @Test
    void addTimeline_persistsEntryWithAlertIdAndType() {
        service.addTimeline("a1", "assign", "admin", "分配：x → y");
        ArgumentCaptor<AlertTimelineEntity> cap = ArgumentCaptor.forClass(AlertTimelineEntity.class);
        verify(timelineRepo).save(cap.capture());
        assertThat(cap.getValue().getAlertId()).isEqualTo("a1");
        assertThat(cap.getValue().getType()).isEqualTo("assign");
        assertThat(cap.getValue().getTenantId()).isEqualTo(TENANT);
    }

    @Test
    void allForTenant_delegatesToRepo() {
        AlertEntity e = entity("a1", "high", "new", TENANT);
        when(repo.findByTenantId(TENANT)).thenReturn(List.of(e));
        assertThat(service.allForTenant()).hasSize(1);
    }

    @Test
    void assignedOpen_filtersClosedAndDelegatesByAssignee() {
        AlertEntity open = entity("a1", "high", "new", TENANT);
        open.setAssignee("bob");
        AlertEntity closed = entity("a2", "high", "closed", TENANT);
        closed.setAssignee("bob");
        when(repo.findByTenantIdAndAssignee(TENANT, "bob")).thenReturn(List.of(open, closed));

        var result = service.assignedOpen("bob");

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getId()).isEqualTo("a1");
    }
}
