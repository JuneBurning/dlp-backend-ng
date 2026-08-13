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
 * {@link SystemSettingsService} 单元测试：mock AgentRegistry（健康/许可证依赖真实 Agent 计数）。
 */
@ExtendWith(MockitoExtension.class)
class SystemSettingsServiceTest {

    private static final String TENANT = "t-acme";

    @Mock
    private AgentRegistry agentRegistry;

    private SystemSettingsService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, java.util.UUID.randomUUID().toString()));
        service = new SystemSettingsService(agentRegistry, new TenantGuard(new InMemorySecurityAuditAlerter()));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    // ---- SMTP / LDAP / SIEM / Retention 配置读写 ----

    @Test
    void getSmtp_seeded_returnsCopy() {
        Map<String, Object> smtp = service.getSmtp();
        assertThat(smtp).containsEntry("host", "smtp.corp.example.com").containsEntry("enabled", true);
        // 返回的是防御性拷贝，修改不影响内部态
        smtp.put("host", "mutated");
        assertThat(service.getSmtp().get("host")).isEqualTo("smtp.corp.example.com");
    }

    @Test
    void saveSmtp_mergesOnlyNonNull() {
        // Map.of 不允许 null 值，故用 HashMap 携带 null 以验证 merge 跳过 null
        Map<String, Object> patch = new java.util.HashMap<>();
        patch.put("host", "new.smtp.com");
        patch.put("port", 587);
        patch.put("enabled", null);
        service.saveSmtp(patch);
        Map<String, Object> smtp = service.getSmtp();
        assertThat(smtp.get("host")).isEqualTo("new.smtp.com");
        assertThat(smtp.get("port")).isEqualTo(587);
        // null 值不覆盖已有
        assertThat(smtp.get("enabled")).isEqualTo(true);
    }

    @Test
    void testSmtp_returnsSuccess() {
        assertThat(service.testSmtp()).containsEntry("success", true);
    }

    @Test
    void getLdap_seeded() {
        Map<String, Object> ldap = service.getLdap();
        assertThat(ldap).containsEntry("serverUrl", "ldap://dc01.corp.example.com:389");
        assertThat(ldap).containsEntry("lastSyncCount", 450);
    }

    @Test
    void saveLdap_merges() {
        service.saveLdap(Map.of("syncInterval", 120));
        assertThat(service.getLdap().get("syncInterval")).isEqualTo(120);
    }

    @Test
    void syncLdap_updatesLastSync() {
        String before = (String) service.getLdap().get("lastSyncTime");
        Map<String, Object> r = service.syncLdap();
        assertThat(r).containsEntry("success", true);
        String after = (String) service.getLdap().get("lastSyncTime");
        assertThat(after).isNotEqualTo(before);
        assertThat(service.getLdap().get("lastSyncResult")).isEqualTo("success");
    }

    @Test
    void getSiem_saveSiem_roundTrip() {
        assertThat(service.getSiem().get("type")).isEqualTo("elasticsearch");
        service.saveSiem(Map.of("host", "siem2.corp", "port", 9300));
        Map<String, Object> siem = service.getSiem();
        assertThat(siem.get("host")).isEqualTo("siem2.corp");
        assertThat(siem.get("port")).isEqualTo(9300);
    }

    @Test
    void getRetention_seeded_hasFourPolicies() {
        Map<String, Object> r = service.getRetention();
        assertThat((List<?>) r.get("policies")).hasSize(4);
        assertThat(r).containsEntry("storageUsedGb", 1280);
    }

    @Test
    void saveRetention_merges() {
        service.saveRetention(Map.of("autoCleanEnabled", false));
        assertThat(service.getRetention().get("autoCleanEnabled")).isEqualTo(false);
    }

    // ---- Webhooks ----

    @Test
    void listWebhooks_seeded_hasThree() {
        Map<String, Object> r = service.listWebhooks();
        assertThat(r).containsEntry("total", 3);
        assertThat((List<?>) r.get("items")).hasSize(3);
    }

    @Test
    void createWebhook_generatesIdAndDefaults() {
        Map<String, Object> w = service.createWebhook(Map.of(
                "name", "新钩子", "type", "soar", "url", "https://x.corp/hook"));
        assertThat(w.get("id")).asString().startsWith("wh-");
        assertThat(w.get("name")).isEqualTo("新钩子");
        assertThat(w.get("enabled")).isEqualTo(true); // 缺省启用
        assertThat((List<?>) w.get("events")).isEmpty(); // 缺省空列表
    }

    @Test
    void updateWebhook_existing_merges() {
        Map<String, Object> r = service.updateWebhook("wh-1", Map.of("enabled", false, "name", "改名"));
        assertThat(r).containsEntry("success", true).containsEntry("id", "wh-1");
        // 已合并到内部态：wh-1 仍在列表
        boolean found = ((List<?>) service.listWebhooks().get("items")).stream()
                .anyMatch(o -> "wh-1".equals(((Map<?, ?>) o).get("id")));
        assertThat(found).isTrue();
    }

    @Test
    void updateWebhook_unknown_returnsFailure() {
        Map<String, Object> r = service.updateWebhook("wh-missing", Map.of("name", "x"));
        assertThat(r).containsEntry("success", false);
    }

    @Test
    void deleteWebhook_removes() {
        assertThat(service.deleteWebhook("wh-2")).containsEntry("success", true);
        assertThat(((List<?>) service.listWebhooks().get("items"))).hasSize(2);
    }

    @Test
    void testWebhook_stampsLastTriggered() {
        Map<String, Object> r = service.testWebhook("wh-1");
        assertThat(r).containsEntry("success", true);
        // 内部态被更新 lastTriggered
        boolean stamped = ((List<?>) service.listWebhooks().get("items")).stream()
                .anyMatch(o -> "wh-1".equals(((Map<?, ?>) o).get("id"))
                        && ((Map<?, ?>) o).get("lastTriggered") != null);
        assertThat(stamped).isTrue();
    }

    // ---- License / Health ----

    @Test
    void getLicense_reflectsAgentCount() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "online"), agent("a2", "offline"), agent("a3", "online")));
        Map<String, Object> l = service.getLicense();
        assertThat(l.get("currentEndpoints")).isEqualTo(3);
        assertThat(l.get("maxEndpoints")).isEqualTo(500);
        assertThat(l.get("status")).isEqualTo("active");
    }

    @Test
    void getHealth_allOnline_reportsHealthy() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "online"), agent("a2", "online")));
        Map<String, Object> h = service.getHealth();
        assertThat(h.get("overall")).isEqualTo("healthy");
        // 最后一项 Agent 通道健康
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> components = (List<Map<String, Object>>) h.get("components");
        Map<String, Object> agentComp = components.get(components.size() - 1);
        assertThat(agentComp.get("status")).isEqualTo("healthy");
    }

    @Test
    void getHealth_partialOnline_reportsWarning() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of(
                agent("a1", "online"), agent("a2", "offline")));
        Map<String, Object> h = service.getHealth();
        assertThat(h.get("overall")).isEqualTo("warning");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> components = (List<Map<String, Object>>) h.get("components");
        Map<String, Object> agentComp = components.get(components.size() - 1);
        assertThat(agentComp.get("status")).isEqualTo("warning");
    }

    @Test
    void getHealth_noAgents_reportsHealthy() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());
        Map<String, Object> h = service.getHealth();
        assertThat(h.get("overall")).isEqualTo("healthy");
    }

    private AgentSummary agent(String id, String status) {
        return new AgentSummary(id, TENANT, "host-" + id, "linux", "4.2.1",
                status, 1, Instant.now(), Instant.now());
    }
}
