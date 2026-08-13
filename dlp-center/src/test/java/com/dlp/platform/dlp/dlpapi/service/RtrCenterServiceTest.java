package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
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
import static org.mockito.Mockito.when;

/**
 * {@link RtrCenterService} 单元测试：mock AgentRegistry（会话主机派生自真实 Agent 列表）。
 */
@ExtendWith(MockitoExtension.class)
class RtrCenterServiceTest {

    private static final String TENANT = "t-acme";

    @Mock
    private AgentRegistry agentRegistry;

    private RtrCenterService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, java.util.UUID.randomUUID().toString()));
        service = new RtrCenterService(agentRegistry, new TenantGuard(new InMemorySecurityAuditAlerter()));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    // ---- bootstrap ----

    @Test
    void bootstrap_withAgents_seedsSessionsAndSummary() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "online"), agent("a2", "online"),
                agent("a3", "offline"), agent("a4", "online")));
        Map<String, Object> r = service.bootstrap(null, null, null, null);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> sessions = (List<Map<String, Object>>) r.get("sessions");
        assertThat(sessions).hasSize(4);

        @SuppressWarnings("unchecked")
        Map<String, Object> summary = (Map<String, Object>) r.get("summary");
        // idx%4: 0 active, 1 collecting, 2 contained, 3 restored
        assertThat(summary.get("total")).isEqualTo(4);
        assertThat(summary.get("active")).isEqualTo(1L);
        assertThat(summary.get("collecting")).isEqualTo(1L);
        assertThat(summary.get("contained")).isEqualTo(1L);
        assertThat(summary.get("restored")).isEqualTo(1L);

        // playbook 目录种子数据
        assertThat((List<?>) r.get("playbookCatalog")).hasSize(3);
    }

    @Test
    void bootstrap_noAgents_seedsFallbackSession() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> sessions = (List<Map<String, Object>>)
                service.bootstrap(null, null, null, null).get("sessions");
        assertThat(sessions).hasSize(1);
        assertThat(sessions.get(0).get("host")).isEqualTo("rd-02.corp");
    }

    @Test
    void bootstrap_keywordFilter_matchesHostOrOwner() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "online"), agent("a2", "online")));
        // host = "host-a1" → owner "李四"（rd 命中）
        Map<String, Object> r = service.bootstrap("a1", null, null, null);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> sessions = (List<Map<String, Object>>) r.get("sessions");
        assertThat(sessions).hasSize(1);
        assertThat(sessions.get(0).get("host")).asString().contains("a1");
    }

    @Test
    void bootstrap_platformFilter_applies() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "online"), agent("a2", "online")));
        // idx0 → linux, idx1 → windows
        Map<String, Object> r = service.bootstrap(null, "linux", null, null);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> sessions = (List<Map<String, Object>>) r.get("sessions");
        assertThat(sessions).allSatisfy(s -> assertThat(s.get("platform")).isEqualTo("linux"));
    }

    @Test
    void bootstrap_statusFilter_applies() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "online"), agent("a2", "online"),
                agent("a3", "offline"), agent("a4", "online")));
        // idx0=active, idx1=collecting, idx2=contained, idx3=restored
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> sessions = (List<Map<String, Object>>)
                service.bootstrap(null, null, null, "contained").get("sessions");
        assertThat(sessions).hasSize(1);
        assertThat(sessions.get(0).get("status")).isEqualTo("contained");
    }

    @Test
    void bootstrap_severityFilter_applies() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "online"), agent("a2", "online")));
        // idx0=critical, idx1=high
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> sessions = (List<Map<String, Object>>)
                service.bootstrap(null, null, "high", null).get("sessions");
        assertThat(sessions).hasSize(1);
        assertThat(sessions.get(0).get("severity")).isEqualTo("high");
    }

    // ---- sessionDetail ----

    @Test
    void sessionDetail_knownId_returnsEnrichedDetail() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        Map<String, Object> detail = service.sessionDetail("rtr-1");
        assertThat(detail.get("id")).isEqualTo("rtr-1");
        assertThat((List<?>) detail.get("guardrails")).hasSize(3);
        @SuppressWarnings("unchecked")
        List<Object> allowedActions = (List<Object>) detail.get("allowedActions");
        assertThat(allowedActions).contains("run-command", "contain-host");
        assertThat((List<?>) detail.get("commandHistory")).hasSize(2);
        assertThat((List<?>) detail.get("collectionTasks")).hasSize(2);
        assertThat((List<?>) detail.get("playbooks")).hasSize(3);
        assertThat(((Map<?, ?>) detail.get("liveState")).get("connectivity")).isEqualTo("online");
    }

    @Test
    void sessionDetail_unknownId_fallsBackToFirstSession() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        // 未知的 id → 回退到第一个会话
        Map<String, Object> detail = service.sessionDetail("nonexistent");
        // 仍返回有效详情（回退到 rtr-1）
        assertThat(detail.get("allowedActions")).isNotNull();
        assertThat((List<?>) detail.get("commandHistory")).hasSize(2);
    }

    // ---- executeAction ----

    @Test
    void executeAction_containHost_setsStatusContained() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        Map<String, Object> r = service.executeAction("rtr-1", Map.of("action", "contain-host"));
        assertThat(r).containsEntry("success", true);
        assertThat(r.get("message")).asString().contains("遏制");
        // 状态已持久到内存会话
        Map<String, Object> detail = service.sessionDetail("rtr-1");
        assertThat(detail.get("status")).isEqualTo("contained");
    }

    @Test
    void executeAction_releaseHost_setsStatusRestored() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        // 先 contain 再 release
        service.executeAction("rtr-1", Map.of("action", "contain-host"));
        Map<String, Object> r = service.executeAction("rtr-1", Map.of("action", "release-host"));
        assertThat(r).containsEntry("success", true);
        assertThat(service.sessionDetail("rtr-1").get("status")).isEqualTo("restored");
    }

    @Test
    void executeAction_runCommand_includesCommandInMessage() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        Map<String, Object> r = service.executeAction("rtr-1",
                Map.of("action", "run-command", "command", "whoami"));
        assertThat(r.get("message")).asString().contains("whoami");
    }

    @Test
    void executeAction_runPlaybook_includesPlaybookId() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        Map<String, Object> r = service.executeAction("rtr-1",
                Map.of("action", "run-playbook", "playbookId", "rtr-pb-1"));
        assertThat(r.get("message")).asString().contains("rtr-pb-1");
    }

    @Test
    void executeAction_collectTriage_returnsSuccess() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        Map<String, Object> r = service.executeAction("rtr-1", Map.of("action", "collect-triage"));
        assertThat(r).containsEntry("success", true);
        assertThat(r.get("message")).asString().contains("分诊");
    }

    @Test
    void executeAction_unknownAction_returnsGenericMessage() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        Map<String, Object> r = service.executeAction("rtr-1", Map.of("action", "custom-thing"));
        assertThat(r).containsEntry("success", true);
        assertThat(r.get("message")).asString().contains("custom-thing");
    }

    @Test
    void executeAction_nullPayload_returnsGenericMessage() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        Map<String, Object> r = service.executeAction("rtr-1", null);
        assertThat(r).containsEntry("success", true);
    }

    // ---- batch ----

    @Test
    void batch_containHost_updatesCount() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "online"), agent("a2", "online"), agent("a3", "online")));
        Map<String, Object> r = service.batch(Map.of(
                "action", "contain-host", "ids", List.of("rtr-1", "rtr-2", "rtr-missing")));
        assertThat(r).containsEntry("success", true);
        assertThat(r.get("count")).isEqualTo(2); // rtr-1 + rtr-2，rtr-missing 不存在
        assertThat(service.sessionDetail("rtr-1").get("status")).isEqualTo("contained");
        assertThat(service.sessionDetail("rtr-2").get("status")).isEqualTo("contained");
    }

    @Test
    void batch_releaseHost_updatesCount() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "online"), agent("a2", "online")));
        service.batch(Map.of("action", "contain-host", "ids", List.of("rtr-1", "rtr-2")));
        Map<String, Object> r = service.batch(Map.of(
                "action", "release-host", "ids", List.of("rtr-1", "rtr-2")));
        assertThat(r.get("count")).isEqualTo(2);
        assertThat(service.sessionDetail("rtr-1").get("status")).isEqualTo("restored");
    }

    @Test
    void batch_unknownAction_zeroMutations() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        Map<String, Object> r = service.batch(Map.of(
                "action", "unknown", "ids", List.of("rtr-1")));
        // count 仍计入（会话存在），但状态未变
        assertThat(r.get("count")).isEqualTo(1);
        assertThat(service.sessionDetail("rtr-1").get("status")).isEqualTo("active");
    }

    @Test
    void batch_nullPayload_returnsZero() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("a1", "online")));
        Map<String, Object> r = service.batch(null);
        assertThat(r).containsEntry("success", true);
        assertThat(r.get("count")).isEqualTo(0);
    }

    private AgentSummary agent(String id, String status) {
        return new AgentSummary(id, TENANT, "host-" + id, "linux", "4.2.1",
                status, 1, Instant.now(), Instant.now());
    }
}
