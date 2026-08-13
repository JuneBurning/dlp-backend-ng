package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.AlertComment;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.AlertGroupListResult;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.DisposalReport;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.SlaStats;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.WorkbenchData;
import com.dlp.platform.dlp.dlpapi.repository.AlertCommentJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertGroupEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertGroupJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.AlertTimelineEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertTimelineJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 告警工作流服务单元测试（JPA 仓库 + AlertService 均 mock；TenantGuard/JsonSupport 真实）。
 */
@ExtendWith(MockitoExtension.class)
class AlertWorkflowServiceTest {

    private static final String TENANT = "t1";

    @Mock
    AlertGroupJpaRepository groupRepo;
    @Mock
    AlertTimelineJpaRepository timelineRepo;
    @Mock
    AlertCommentJpaRepository commentRepo;
    @Mock
    AlertService alertService;

    private TenantGuard guard;
    private JsonSupport json;
    private AlertWorkflowService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req"));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        json = new JsonSupport(new ObjectMapper());
        service = new AlertWorkflowService(groupRepo, timelineRepo, commentRepo, alertService, guard, json);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AlertEntity alert(String id, String assignee, String status) {
        AlertEntity e = new AlertEntity();
        e.setId(id);
        e.setTenantId(TENANT);
        e.setSeverity("high");
        e.setTitle("title-" + id);
        e.setUserAccount("u");
        e.setHostname("h");
        e.setSource("endpoint");
        e.setTime(Instant.parse("2024-01-01T00:00:00Z"));
        e.setStatus(status);
        e.setAssignee(assignee);
        e.setSlaDeadline(Instant.now().plus(Duration.ofHours(1)));
        e.setCreatedAt(Instant.parse("2024-01-01T00:00:01Z"));
        e.setUpdatedAt(Instant.parse("2024-01-01T00:00:02Z"));
        return e;
    }

    private AlertGroupEntity group(String id, String status, String severity) {
        AlertGroupEntity g = new AlertGroupEntity();
        g.setId(id);
        g.setTenantId(TENANT);
        g.setTitle("group-" + id);
        g.setSeverity(severity);
        g.setRuleName("rule");
        g.setAggregationKey("key");
        g.setMemberCount(3);
        g.setFirstTime(Instant.parse("2024-01-01T00:00:00Z"));
        g.setLastTime(Instant.parse("2024-01-02T00:00:00Z"));
        g.setEntities("[\"host1\"]");
        g.setStatus(status);
        g.setCreatedAt(Instant.parse("2024-01-01T00:00:00Z"));
        g.setUpdatedAt(Instant.parse("2024-01-02T00:00:00Z"));
        return g;
    }

    @Test
    void workbench_filtersMineAndAggregatesTeam() {
        AlertEntity mine = alert("a1", "admin", "new");
        AlertEntity theirs = alert("a2", "bob", "closed");
        when(alertService.allForTenant()).thenReturn(List.of(mine, theirs));

        WorkbenchData data = service.workbench();

        assertThat(data.myAlerts()).hasSize(1);
        assertThat(data.myAlerts().get(0).id()).isEqualTo("a1");
        assertThat(data.teamWorkload()).hasSize(2);
        assertThat(data.teamWorkload()).extracting(w -> w.analyst()).contains("admin", "bob");
    }

    @Test
    void slaStats_empty_returnsZeros() {
        when(alertService.allForTenant()).thenReturn(List.of());
        SlaStats stats = service.slaStats();
        assertThat(stats.disposalRate()).isZero();
        assertThat(stats.mttd()).isZero();
        assertThat(stats.mttr()).isZero();
    }

    @Test
    void slaStats_withClosed_computesDisposalRate() {
        AlertEntity open = alert("a1", "admin", "new");
        AlertEntity closed = alert("a2", "bob", "closed");
        closed.setCreatedAt(Instant.parse("2024-01-01T00:00:00Z"));
        closed.setClosedAt(Instant.parse("2024-01-01T02:00:00Z"));
        when(alertService.allForTenant()).thenReturn(List.of(open, closed));

        SlaStats stats = service.slaStats();

        // 1 of 2 closed → 50%
        assertThat(stats.disposalRate()).isEqualTo(50.0);
        assertThat(stats.mttr()).isPositive();
    }

    @Test
    void groups_filtersAndComputesStats() {
        AlertGroupEntity g1 = group("g1", "open", "high");
        AlertGroupEntity g2 = group("g2", "closed", "low");
        when(groupRepo.findByTenantId(TENANT)).thenReturn(List.of(g1, g2));

        AlertGroupListResult result = service.groups("open", null, null, 1, 20);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).id()).isEqualTo("g1");
        assertThat(result.stats().totalGroups()).isEqualTo(1);
        assertThat(result.stats().openGroups()).isEqualTo(1L);
        assertThat(result.stats().totalAlerts()).isEqualTo(3L);
    }

    @Test
    void groupDetail_happy_returnsMembers() {
        AlertGroupEntity g = group("g1", "open", "high");
        when(groupRepo.findById("g1")).thenReturn(Optional.of(g));
        AlertEntity a = alert("a1", "admin", "new");
        when(alertService.groupMembers("g1")).thenReturn(List.of(a));
        when(alertService.toMember(any())).thenReturn(
                new com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.AlertGroupMember(
                        "a1", "high", "title-a1", "u", "h", "endpoint",
                        "2024-01-01T00:00:00Z", "new", "rule"));

        var detail = service.groupDetail("g1");

        assertThat(detail.id()).isEqualTo("g1");
        assertThat(detail.memberCount()).isEqualTo(3);
        assertThat(detail.members()).hasSize(1);
        assertThat(detail.members().get(0).id()).isEqualTo("a1");
    }

    @Test
    void assign_happy_setsAssigneeAndWritesTimeline() {
        AlertEntity e = alert("a1", null, "new");
        when(alertService.requireOwned("a1")).thenReturn(e);

        var r = service.assign("a1", "bob");

        assertThat(r).containsEntry("success", true);
        assertThat(e.getAssignee()).isEqualTo("bob");
        verify(alertService).save(e);
        verify(alertService).addTimeline(eq("a1"), eq("assign"), eq("admin"), anyString());
    }

    @Test
    void assign_blankAssignee_rejected() {
        assertThatThrownBy(() -> service.assign("a1", "  ")).isInstanceOf(ValidationException.class);
    }

    @Test
    void transfer_happy_updatesAssigneeAndTimeline() {
        AlertEntity e = alert("a1", "bob", "new");
        when(alertService.requireOwned("a1")).thenReturn(e);

        var r = service.transfer("a1", "carol", "handoff");

        assertThat(r).containsEntry("success", true);
        assertThat(e.getAssignee()).isEqualTo("carol");
        verify(alertService).save(e);
        verify(alertService).addTimeline(eq("a1"), eq("transfer"), eq("admin"), anyString());
    }

    @Test
    void transfer_blankTarget_rejected() {
        assertThatThrownBy(() -> service.transfer("a1", "", "reason")).isInstanceOf(ValidationException.class);
    }

    @Test
    void timeline_happy_returnsSortedEntries() {
        AlertEntity e = alert("a1", "admin", "new");
        when(alertService.requireOwned("a1")).thenReturn(e);
        AlertTimelineEntity t1 = new AlertTimelineEntity();
        t1.setId("t1");
        t1.setType("assign");
        t1.setOperator("admin");
        t1.setMentions("[]");
        t1.setTime(Instant.parse("2024-01-01T01:00:00Z"));
        AlertTimelineEntity t2 = new AlertTimelineEntity();
        t2.setId("t2");
        t2.setType("close");
        t2.setOperator("admin");
        t2.setMentions("[]");
        t2.setTime(Instant.parse("2024-01-01T02:00:00Z"));
        when(timelineRepo.findByAlertId("a1")).thenReturn(List.of(t2, t1));

        var result = service.timeline("a1");

        assertThat(result).hasSize(2);
        // sorted ascending by time: t1 (01:00) before t2 (02:00)
        assertThat(result.get(0).id()).isEqualTo("t1");
        assertThat(result.get(1).id()).isEqualTo("t2");
    }

    @Test
    void addComment_happy_persistsCommentAndTimeline() {
        AlertEntity e = alert("a1", "admin", "new");
        when(alertService.requireOwned("a1")).thenReturn(e);

        AlertComment c = service.addComment("a1", "needs review", List.of("bob"));

        assertThat(c.content()).isEqualTo("needs review");
        assertThat(c.mentions()).containsExactly("bob");
        verify(commentRepo).save(any());
        verify(alertService).addTimeline(eq("a1"), eq("comment"), eq("admin"), eq("needs review"));
    }

    @Test
    void addComment_blankContent_rejected() {
        assertThatThrownBy(() -> service.addComment("a1", "  ", null)).isInstanceOf(ValidationException.class);
    }

    @Test
    void close_happy_setsClosedAndReport() {
        AlertEntity e = alert("a1", "admin", "new");
        when(alertService.requireOwned("a1")).thenReturn(e);
        DisposalReport report = new DisposalReport("summary", "rootCause", "steps", "conclusion", "T-1");

        var r = service.close("a1", report);

        assertThat(r).containsEntry("success", true);
        assertThat(e.getStatus()).isEqualTo("closed");
        assertThat(e.getClosedAt()).isNotNull();
        assertThat(e.getDisposalReport()).contains("conclusion");
        verify(alertService).save(e);
        verify(alertService).addTimeline(eq("a1"), eq("close"), eq("admin"), anyString());
    }
}
