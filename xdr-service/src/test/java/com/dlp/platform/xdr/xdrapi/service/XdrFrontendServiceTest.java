package com.dlp.platform.xdr.xdrapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.storage.TrendBucket;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.xdr.xdrapi.repository.XdrDataEntity;
import com.dlp.platform.xdr.xdrapi.repository.XdrDataRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * {@link XdrFrontendService} 单元测试。
 *
 * <p>{@code XdrFrontendIntegrationTest} 已用 @SpringBootTest 覆盖 18 端点形状与少量过滤。
 * 本类补充单元级覆盖：各方法的过滤/排序/统计/分页/缺失数据分支逻辑，用 mock
 * {@link XdrDataRepository}（JPA）+ mock {@link TimeSeriesStore} + 真实
 * {@link TenantGuard}/{@link TenantContextHolder} 隔离驱动。
 */
@ExtendWith(MockitoExtension.class)
class XdrFrontendServiceTest {

    private static final String TENANT = "t-default";

    @Mock
    private XdrDataRepository repo;
    @Mock
    private TimeSeriesStore timeSeriesStore;

    private final ObjectMapper mapper = new ObjectMapper();
    private XdrFrontendService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        service = new XdrFrontendService(repo, mapper,
                new TenantGuard(new InMemorySecurityAuditAlerter()), timeSeriesStore);
        // realtime() 默认会聚合趋势；默认返回空避免 UnnecessaryStubbingException
        lenient().when(timeSeriesStore.trend(eq(TENANT), eq("xdr_alert_trend"),
                        any(), any(), any())).thenReturn(List.of());
        lenient().when(timeSeriesStore.countByDimension(eq(TENANT), eq("xdr_alert_trend"),
                        eq("severity"), any(), any())).thenReturn(Map.of());
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    // ---- 辅助 ----

    @SafeVarargs
    private static LinkedHashMap<String, Object> m(Object... kv) {
        var map = new LinkedHashMap<String, Object>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    private List<XdrDataEntity> rows(String kind, List<Map<String, Object>> ms) throws Exception {
        List<XdrDataEntity> out = new ArrayList<>();
        int seq = 1;
        for (Map<String, Object> row : ms) {
            out.add(new XdrDataEntity((String) row.get("id"), TENANT, kind, seq++,
                    mapper.writeValueAsString(row)));
        }
        return out;
    }

    private XdrDataEntity blob(String kind, String id, Map<String, Object> body) throws Exception {
        return new XdrDataEntity(id, TENANT, kind, 1, mapper.writeValueAsString(body));
    }

    private List<Map<String, Object>> realtimeRows() {
        return List.of(
                m("id", "rt-1", "title", "PowerShell 编码执行", "summary", "主机 h1 调用 -EncodedCommand",
                        "severity", "critical", "source", "endpoint", "status", "new",
                        "time", "2026-07-12 10:23:00", "host", "h1", "ip", "1.1.1.1",
                        "process", "powershell.exe", "engine", "行为引擎",
                        "autoAction", "已隔离主机", "actions", List.of("处置")),
                m("id", "rt-2", "title", "C2 外联", "summary", "h2 解析 c2.evil.net",
                        "severity", "high", "source", "network", "status", "new",
                        "time", "2026-07-12 10:21:00", "host", "h2", "ip", "2.2.2.2",
                        "process", "svchost.exe", "engine", "流量引擎",
                        "autoAction", "待处理", "actions", List.of("处置")),
                m("id", "rt-3", "title", "身份异常登录", "summary", "管理员异地登录",
                        "severity", "medium", "source", "identity", "status", "confirmed",
                        "time", "2026-07-12 09:50:00", "host", "h3", "ip", "3.3.3.3",
                        "process", "sshd", "engine", "身份引擎",
                        "autoAction", "已告警", "actions", List.of("处置")));
    }

    // ============ realtime ============

    @Test
    void realtime_severityFilter_returnsOnlyMatching() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "realtime"))
                .thenReturn(rows("realtime", realtimeRows()));

        Map<String, Object> resp = service.realtime(Map.of("severity", "critical"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id")).isEqualTo("rt-1");
        assertThat(((Map<?, ?>) resp.get("stats")).get("critical")).isEqualTo(1);
    }

    @Test
    void realtime_keywordFilter_matchesTitleAndHost() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "realtime"))
                .thenReturn(rows("realtime", realtimeRows()));

        Map<String, Object> resp = service.realtime(Map.of("keyword", "PowerShell"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id")).isEqualTo("rt-1");

        // host 关键字命中
        resp = service.realtime(Map.of("keyword", "h2"));
        items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id")).isEqualTo("rt-2");
    }

    @Test
    void realtime_sourceAndStatusFilters_combined() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "realtime"))
                .thenReturn(rows("realtime", realtimeRows()));

        Map<String, Object> resp = service.realtime(Map.of("source", "network", "status", "new"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id")).isEqualTo("rt-2");
    }

    @Test
    void realtime_sortNewestVsOldest_reversesOrder() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "realtime"))
                .thenReturn(rows("realtime", realtimeRows()));

        Map<String, Object> newest = service.realtime(Map.of("sort", "newest"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> newestItems = (List<Map<String, Object>>) newest.get("items");
        assertThat(newestItems.get(0).get("id")).isEqualTo("rt-1"); // 10:23 最新

        Map<String, Object> oldest = service.realtime(Map.of("sort", "oldest"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> oldestItems = (List<Map<String, Object>>) oldest.get("items");
        assertThat(oldestItems.get(0).get("id")).isEqualTo("rt-3"); // 09:50 最早
    }

    @Test
    void realtime_stats_autoBlockedCountsActionsStartingWithYi() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "realtime"))
                .thenReturn(rows("realtime", realtimeRows()));

        Map<String, Object> resp = service.realtime(Map.of());
        Map<?, ?> stats = (Map<?, ?>) resp.get("stats");
        // rt-1 已隔离、rt-3 已告警 → 2 个 autoBlocked
        assertThat(stats.get("autoBlocked")).isEqualTo(2);
        assertThat(stats.get("critical")).isEqualTo(1);
        assertThat(stats.get("high")).isEqualTo(1);
        assertThat(stats.get("medium")).isEqualTo(1);
        assertThat(stats.get("low")).isEqualTo(0);
    }

    @Test
    void realtime_paginationOutOfRange_rejected() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "realtime"))
                .thenReturn(rows("realtime", realtimeRows()));

        assertThatThrownBy(() -> service.realtime(Map.of("page", 9999)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void realtime_paginationReturnsPageSlice() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "realtime"))
                .thenReturn(rows("realtime", realtimeRows()));

        Map<String, Object> resp = service.realtime(Map.of("page", 1, "pageSize", 2));
        assertThat(resp.get("total")).isEqualTo(3L);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(2);
    }

    // ============ queue ============

    private List<Map<String, Object>> queueRows() {
        return List.of(
                m("id", "q-1", "alertId", "rt-1", "title", "PowerShell", "host", "h1", "ip", "1.1.1.1",
                        "process", "ps", "user", "u1", "severity", "critical", "source", "endpoint",
                        "status", "investigating", "queue", "mine", "riskScore", 88, "sla", "warning",
                        "domain", "Endpoint", "tags", List.of("横向"),
                        "automation", m("status", "pending", "eligible", true),
                        "aiTriage", m()),
                m("id", "q-2", "alertId", "rt-2", "title", "C2", "host", "h2", "ip", "2.2.2.2",
                        "process", "svc", "user", "u2", "severity", "high", "source", "network",
                        "status", "new", "queue", "all", "riskScore", 76, "sla", "normal",
                        "domain", "Network", "tags", List.of("C2"),
                        "automation", m("status", "executed", "eligible", true),
                        "aiTriage", m()),
                m("id", "q-3", "alertId", "rt-3", "title", "Login", "host", "h3", "ip", "3.3.3.3",
                        "process", "sshd", "user", "u3", "severity", "medium", "source", "identity",
                        "status", "false_positive", "queue", "team", "riskScore", 40, "sla", "normal",
                        "domain", "Identity", "tags", List.of("身份"),
                        "automation", m("status", "auto_closed", "eligible", false),
                        "aiTriage", m()),
                m("id", "q-4", "alertId", "rt-4", "title", "RDP", "host", "h4", "ip", "4.4.4.4",
                        "process", "mstsc", "user", "u4", "severity", "high", "source", "endpoint",
                        "status", "closed", "queue", "team", "riskScore", 72, "sla", "breached",
                        "domain", "Endpoint", "tags", List.of("横向"),
                        "automation", m("status", "manual_required", "eligible", false),
                        "aiTriage", m()));
    }

    @Test
    void queue_countsReflectTabsAndAutomationStatuses() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "queue"))
                .thenReturn(rows("queue", queueRows()));

        Map<String, Object> resp = service.queue(Map.of());
        Map<?, ?> counts = (Map<?, ?>) resp.get("counts");
        assertThat(counts.get("all")).isEqualTo(4);
        assertThat(counts.get("mine")).isEqualTo(1);   // q-1
        assertThat(counts.get("team")).isEqualTo(2);   // q-3, q-4
        assertThat(counts.get("closed")).isEqualTo(1); // q-4
        assertThat(counts.get("falsePositive")).isEqualTo(1); // q-3
        assertThat(counts.get("aiHandled")).isEqualTo(2);      // executed + auto_closed
        assertThat(counts.get("manualReview")).isEqualTo(1);  // manual_required
    }

    @Test
    void queue_tabFilter_limitsItems() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "queue"))
                .thenReturn(rows("queue", queueRows()));

        Map<String, Object> resp = service.queue(Map.of("tab", "mine"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id")).isEqualTo("q-1");
    }

    @Test
    void queue_automationEligibleFilter() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "queue"))
                .thenReturn(rows("queue", queueRows()));

        Map<String, Object> resp = service.queue(Map.of("automation", "eligible"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(2); // q-1, q-2 eligible=true
        assertThat(items).extracting(m -> m.get("id")).containsExactlyInAnyOrder("q-1", "q-2");
    }

    // ============ correlation ============

    private List<Map<String, Object>> correlationRows() {
        return List.of(
                m("id", "cc-1", "incidentId", "inc-1", "title", "凭据窃取横向扩散", "status", "open",
                        "riskScore", 90, "tags", List.of("横向", "凭据"),
                        "signals", List.of(m("module", "Endpoint"), m("module", "Memory"))),
                m("id", "cc-2", "incidentId", "inc-2", "title", "C2 外联", "status", "contained",
                        "riskScore", 76, "tags", List.of("C2"),
                        "signals", List.of(m("module", "Network"))),
                m("id", "cc-3", "incidentId", "inc-3", "title", "身份盗用", "status", "open",
                        "riskScore", 60, "tags", List.of("身份"),
                        "signals", List.of(m("module", "Identity"))));
    }

    @Test
    void correlation_keywordFilterAndStats() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "correlation"))
                .thenReturn(rows("correlation", correlationRows()));

        // 关键字过滤：仅命中 cc-1（title 含"凭据"、tags 含"凭据"）
        Map<String, Object> filtered = service.correlation("凭据");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) filtered.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id")).isEqualTo("cc-1");
        // stats 基于过滤后集合：cc-1 open + 高风险 + 跨模块
        Map<?, ?> fstats = (Map<?, ?>) filtered.get("stats");
        assertThat(fstats.get("activeCases")).isEqualTo(1);
        assertThat(fstats.get("highRiskCases")).isEqualTo(1);
        assertThat(fstats.get("autoHandled")).isEqualTo(0);
        assertThat(fstats.get("endpointLinked")).isEqualTo(1);
        assertThat(fstats.get("identityLinked")).isEqualTo(0);

        // 全量 stats（关键字为空）
        Map<String, Object> all = service.correlation(null);
        Map<?, ?> stats = (Map<?, ?>) all.get("stats");
        assertThat(stats.get("activeCases")).isEqualTo(2); // open: cc-1, cc-3
        assertThat(stats.get("highRiskCases")).isEqualTo(1); // riskScore>=80: 仅 cc-1(90)
        assertThat(stats.get("autoHandled")).isEqualTo(1); // contained: cc-2
        assertThat(stats.get("endpointLinked")).isEqualTo(1); // 凭据/横向: cc-1
        assertThat(stats.get("identityLinked")).isEqualTo(1); // 身份 tag: cc-3
    }

    @Test
    void correlation_crossModuleCountsMultiModuleSignals() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "correlation"))
                .thenReturn(rows("correlation", correlationRows()));

        Map<String, Object> resp = service.correlation(null);
        Map<?, ?> stats = (Map<?, ?>) resp.get("stats");
        // cc-1 有 Endpoint+Memory 两个 module → crossModule；cc-2/cc-3 单 module
        assertThat(stats.get("crossModule")).isEqualTo(1);
    }

    // ============ rules ============

    private List<Map<String, Object>> ruleRows() {
        return List.of(
                m("id", "ar-1", "name", "PowerShell 检测", "description", "编码执行", "category", "built_in",
                        "severity", "critical", "source", "endpoint", "enabled", true),
                m("id", "ar-2", "name", "C2 域名", "description", "命中 TI", "category", "built_in",
                        "severity", "high", "source", "network", "enabled", true),
                m("id", "ar-3", "name", "云 AK", "description", "频率超基线", "category", "custom",
                        "severity", "medium", "source", "cloud", "enabled", true),
                m("id", "ar-4", "name", "MITRE 规则", "description", "凭据", "category", "mitre",
                        "severity", "critical", "source", "memory", "enabled", true),
                m("id", "ar-5", "name", "旧版规则", "description", "已停用", "category", "disabled",
                        "severity", "medium", "source", "endpoint", "enabled", false));
    }

    @Test
    void rules_filtersAndStats() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "rule"))
                .thenReturn(rows("rule", ruleRows()));

        Map<String, Object> resp = service.rules(null, null, null, null);
        Map<?, ?> stats = (Map<?, ?>) resp.get("stats");
        assertThat(stats.get("total")).isEqualTo(5);
        assertThat(stats.get("builtIn")).isEqualTo(2);
        assertThat(stats.get("custom")).isEqualTo(1);
        assertThat(stats.get("mitre")).isEqualTo(1);
        // disabled 计 category=disabled 或 enabled=false
        assertThat(stats.get("disabled")).isEqualTo(1);
    }

    @Test
    void rules_severityAndCategoryFilter() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "rule"))
                .thenReturn(rows("rule", ruleRows()));

        Map<String, Object> resp = service.rules(null, "critical", null, null);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(2); // ar-1, ar-4
    }

    // ============ hunting dashboard ============

    @Test
    void huntingDashboard_metricsAggregatesTasksAndQueries() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "hunt_task")).thenReturn(rows("hunt_task", List.of(
                m("id", "ht-1", "name", "t1", "status", "active", "priority", "high", "hits", 4, "lastRun", "x"),
                m("id", "ht-2", "name", "t2", "status", "paused", "priority", "low", "hits", 0, "lastRun", "x"))));
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "saved_query")).thenReturn(rows("saved_query", List.of(
                m("id", "sq-1", "name", "q1", "language", "eql", "hits", 1, "owner", "a", "visibility", "private"))));
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "hunt_rec")).thenReturn(rows("hunt_rec", List.of(
                m("id", "hr-1", "title", "rec1", "recommendation", "r", "source", "s", "confidence", "high"))));
        when(timeSeriesStore.count(TENANT, "hunt_weekly_hits")).thenReturn(28L);
        when(timeSeriesStore.count(TENANT, "hunt_monthly_runs")).thenReturn(120L);
        when(timeSeriesStore.count(TENANT, "hunt_converted_events")).thenReturn(7L);

        Map<String, Object> resp = service.huntingDashboard();
        Map<?, ?> metrics = (Map<?, ?>) resp.get("metrics");
        assertThat(metrics.get("activeTasks")).isEqualTo(1);
        assertThat(metrics.get("savedQueries")).isEqualTo(1);
        assertThat(metrics.get("weeklyHits")).isEqualTo(28L);
        assertThat(metrics.get("monthlyRuns")).isEqualTo(120L);
        assertThat(metrics.get("convertedEvents")).isEqualTo(7L);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> tasks = (List<Map<String, Object>>) resp.get("tasks");
        assertThat(tasks).hasSize(2);
        assertThat((List<?>) resp.get("recommendations")).hasSize(1);
    }

    // ============ shared queries ============

    @Test
    void sharedQueries_languageFilter() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "shared_query")).thenReturn(rows("shared_query", List.of(
                m("id", "sh-1", "name", "mimikatz", "summary", "s", "language", "eql", "maintainer", "x"),
                m("id", "sh-2", "name", "C2 dns", "summary", "s", "language", "kql", "maintainer", "y"),
                m("id", "sh-3", "name", "cloud sql", "summary", "s", "language", "sql", "maintainer", "z"))));

        Map<String, Object> resp = service.sharedQueries(null, null, "kql");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id")).isEqualTo("sh-2");
    }

    // ============ mitre ============

    @Test
    void mitre_matrixGroupedByTacticAndStats() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "mitre")).thenReturn(rows("mitre", List.of(
                m("id", "T1059", "name", "命令解释器", "tactic", "Execution", "coverage", "strong", "linkedQueries", 2),
                m("id", "T1566", "name", "钓鱼", "tactic", "Execution", "coverage", "strong", "linkedQueries", 0),
                m("id", "T1003", "name", "凭据转储", "tactic", "Credential Access", "coverage", "partial", "linkedQueries", 2),
                m("id", "T1021", "name", "远程服务", "tactic", "Lateral Movement", "coverage", "gap", "linkedQueries", 0))));

        Map<String, Object> resp = service.mitre();
        Map<?, ?> stats = (Map<?, ?>) resp.get("stats");
        assertThat(stats.get("strong")).isEqualTo(2);
        assertThat(stats.get("partial")).isEqualTo(1);
        assertThat(stats.get("gap")).isEqualTo(1);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> matrix = (List<Map<String, Object>>) resp.get("matrix");
        // 按 tactic 分组
        assertThat(matrix).hasSize(3); // Execution, Credential Access, Lateral Movement
        Map<String, Long> byTactic = new LinkedHashMap<>();
        for (Map<String, Object> grp : matrix) {
            byTactic.put((String) grp.get("tactic"), (long) ((List<?>) grp.get("techniques")).size());
        }
        assertThat(byTactic).containsEntry("Execution", 2L);
        assertThat(byTactic).containsEntry("Credential Access", 1L);
        assertThat(byTactic).containsEntry("Lateral Movement", 1L);

        // gaps 仅含 coverage=gap
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> gaps = (List<Map<String, Object>>) resp.get("gaps");
        assertThat(gaps).hasSize(1);
        assertThat(gaps.get(0).get("id")).isEqualTo("T1021");

        // topTechniques 按 linkedQueries 降序取前 5；T1059/T1003 均 linkedQueries=2 居前
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> top = (List<Map<String, Object>>) resp.get("topTechniques");
        assertThat(top).hasSize(4);
        assertThat(top.get(0).get("linkedQueries")).isEqualTo(2);
        // 已按 linkedQueries 降序：前两个为 2，后两个为 0
        assertThat(top.get(top.size() - 1).get("linkedQueries")).isEqualTo(0);
    }

    // ============ endpoint assets ============

    @Test
    void endpointAssets_statsAndDetail() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "endpoint_asset")).thenReturn(rows("endpoint_asset", List.of(
                m("id", "ea-1", "hostId", "h-01", "hostname", "h1", "host", "h1", "ip", "1.1.1.1",
                        "os", "Linux", "status", "online", "risk", "high"),
                m("id", "ea-2", "hostId", "h-02", "hostname", "h2", "host", "h2", "ip", "2.2.2.2",
                        "os", "Linux", "status", "offline", "risk", "low"))));

        Map<String, Object> resp = service.endpointAssets();
        Map<?, ?> stats = (Map<?, ?>) resp.get("stats");
        assertThat(stats.get("activeHosts")).isEqualTo(2);
        assertThat(stats.get("onlineEndpoints")).isEqualTo(1);
        assertThat(stats.get("offlineEndpoints")).isEqualTo(1);
        assertThat(stats.get("riskEndpoints")).isEqualTo(1);
        assertThat(stats.get("staleHosts")).isEqualTo(1); // offline
    }

    @Test
    void hostDetail_unknownId_fallsBackToFirstRowWithOverwrittenHostId() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "host_detail")).thenReturn(rows("host_detail", List.of(
                m("hostId", "h-01", "hostname", "h1", "host", "h1", "ip", "1.1.1.1"))));

        Map<String, Object> resp = service.hostDetail("h-99");
        assertThat(resp.get("hostId")).isEqualTo("h-99");
        assertThat(resp.get("hostname")).isEqualTo("h-99");
        assertThat(resp.get("host")).isEqualTo("h-99");
    }

    @Test
    void hostDetail_knownId_returnsRowAsIs() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "host_detail")).thenReturn(rows("host_detail", List.of(
                m("hostId", "h-01", "hostname", "h1", "host", "h1", "ip", "1.1.1.1"))));

        Map<String, Object> resp = service.hostDetail("h-01");
        assertThat(resp.get("hostId")).isEqualTo("h-01");
        assertThat(resp.get("hostname")).isEqualTo("h1");
    }

    // ============ network traffic ============

    private List<Map<String, Object>> networkRows() {
        return List.of(
                m("id", "ns-1", "source", "h1", "destination", "c2.evil.net", "sourceIp", "1.1.1.1",
                        "destinationIp", "9.9.9.9", "protocol", "HTTPS", "application", "HTTPS",
                        "country", "外", "bytes", "2.3MB", "status", "blocked", "time", "2026-07-12 10:21:00",
                        "verdict", "alert"),
                m("id", "ns-2", "source", "h2", "destination", "10.0.0.5", "sourceIp", "2.2.2.2",
                        "destinationIp", "10.0.0.5", "protocol", "MySQL", "application", "MySQL",
                        "country", "内", "bytes", "5.6MB", "status", "active", "time", "2026-07-12 10:15:00",
                        "verdict", "normal"),
                m("id", "ns-3", "source", "h3", "destination", "10.0.0.9", "sourceIp", "3.3.3.3",
                        "destinationIp", "10.0.0.9", "protocol", "TCP", "application", "自定义",
                        "country", "外", "bytes", "120B", "status", "blocked", "time", "2026-07-12 09:42:00",
                        "verdict", "suspicious"));
    }

    @Test
    void networkTraffic_verdictFilter() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "network_session"))
                .thenReturn(rows("network_session", networkRows()));

        Map<String, Object> resp = service.networkTraffic(Map.of("verdict", "alert"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id")).isEqualTo("ns-1");
    }

    @Test
    void networkTraffic_sortByBytes_descending() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "network_session"))
                .thenReturn(rows("network_session", networkRows()));

        Map<String, Object> resp = service.networkTraffic(Map.of("sort", "bytes"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        // 5.6MB > 2.3MB > 120B
        assertThat(items.get(0).get("id")).isEqualTo("ns-2");
        assertThat(items.get(1).get("id")).isEqualTo("ns-1");
        assertThat(items.get(2).get("id")).isEqualTo("ns-3");
    }

    @Test
    void networkTraffic_stats_countsC2AndSuspicious() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "network_session"))
                .thenReturn(rows("network_session", networkRows()));

        Map<String, Object> resp = service.networkTraffic(Map.of());
        Map<?, ?> stats = (Map<?, ?>) resp.get("stats");
        assertThat(stats.get("totalSessions")).isEqualTo(3);
        assertThat(stats.get("blocked")).isEqualTo(2);
        assertThat(stats.get("suspicious")).isEqualTo(1);
        assertThat(stats.get("c2")).isEqualTo(1); // destination contains c2.evil
    }

    // ============ ids ============

    @Test
    void ids_severityFilterAndSort() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "ids_alert")).thenReturn(rows("ids_alert", List.of(
                m("id", "id-1", "signatureId", "SID-1", "signatureName", "C2", "severity", "high",
                        "classification", "trojan", "category", "c", "action", "alert", "protocol", "TCP",
                        "application", "HTTPS", "source", "h1", "sourceIp", "1.1.1.1",
                        "destination", "c2.evil", "destinationIp", "9.9.9.9", "eventType", "trojan",
                        "ruleset", "ET-open", "riskScore", 85, "time", "2026-07-12 10:21:00"),
                m("id", "id-2", "signatureId", "SID-2", "signatureName", "scan", "severity", "low",
                        "classification", "recon", "category", "c", "action", "drop", "protocol", "TCP",
                        "application", "SCAN", "source", "外", "sourceIp", "9.9.9.9",
                        "destination", "h1", "destinationIp", "1.1.1.1", "eventType", "scan",
                        "ruleset", "ET-open", "riskScore", 30, "time", "2026-07-12 09:42:00"),
                m("id", "id-3", "signatureId", "SID-3", "signatureName", "exploit", "severity", "critical",
                        "classification", "trojan", "category", "c", "action", "reject", "protocol", "TCP",
                        "application", "HTTP", "source", "外", "sourceIp", "8.8.8.8",
                        "destination", "h2", "destinationIp", "2.2.2.2", "eventType", "exploit",
                        "ruleset", "ET-pro", "riskScore", 90, "time", "2026-07-12 09:10:00"))));

        Map<String, Object> resp = service.ids(Map.of("severity", "critical"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) resp.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0).get("id")).isEqualTo("id-3");

        // 默认排序：byTime(newest) 再 severityRank；critical 排前
        Map<String, Object> all = service.ids(Map.of());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> allItems = (List<Map<String, Object>>) all.get("items");
        assertThat(allItems.get(0).get("severity")).isIn("critical", "high");
    }

    // ============ blob methods ============

    @Test
    void blobMethods_whenMissing_throwsPlatformException() {
        when(repo.findFirstByTenantIdAndKind(TENANT, "sandbox")).thenReturn(Optional.empty());
        when(repo.findFirstByTenantIdAndKind(TENANT, "process_memory")).thenReturn(Optional.empty());
        when(repo.findFirstByTenantIdAndKind(TENANT, "cloud_container")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.sandbox()).isInstanceOf(PlatformException.class);
        assertThatThrownBy(() -> service.processMemory("h1")).isInstanceOf(PlatformException.class);
        assertThatThrownBy(() -> service.cloudContainer()).isInstanceOf(PlatformException.class);
    }

    @Test
    void blobMethods_whenPresent_returnParsedPayload() throws Exception {
        Map<String, Object> body = m("key", "value", "nested", m("a", 1));
        when(repo.findFirstByTenantIdAndKind(TENANT, "sandbox")).thenReturn(Optional.of(blob("sandbox", "sb-1", body)));
        when(repo.findFirstByTenantIdAndKind(TENANT, "behavior")).thenReturn(Optional.of(blob("behavior", "bh-1", body)));
        when(repo.findFirstByTenantIdAndKind(TENANT, "cloud_container")).thenReturn(Optional.of(blob("cloud_container", "clb-1", body)));
        when(repo.findFirstByTenantIdAndKind(TENANT, "cloud_discovery")).thenReturn(Optional.of(blob("cloud_discovery", "cd-1", body)));
        when(repo.findFirstByTenantIdAndKind(TENANT, "cloud_serverless")).thenReturn(Optional.of(blob("cloud_serverless", "cs-1", body)));

        assertThat(service.sandbox()).containsEntry("key", "value");
        assertThat(service.behavior("win-srv-01")).containsEntry("key", "value");
        assertThat(service.cloudContainer()).containsEntry("key", "value");
        assertThat(service.cloudDiscovery()).containsEntry("key", "value");
        assertThat(service.cloudServerless()).containsEntry("key", "value");
    }

    @Test
    void processMemory_returnsBlobPayload() throws Exception {
        Map<String, Object> body = m("focusProcess", m("name", "powershell.exe"), "processes", List.of());
        when(repo.findFirstByTenantIdAndKind(TENANT, "process_memory")).thenReturn(Optional.of(blob("process_memory", "pm-1", body)));

        Map<String, Object> resp = service.processMemory("h1");
        assertThat(resp.get("focusProcess")).isInstanceOf(Map.class);
    }

    // ============ hunting queries (static shape) ============

    @Test
    void huntingQueries_returnsStaticShapeAndExamples() throws Exception {
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "saved_query")).thenReturn(rows("saved_query", List.of(
                m("id", "sq-1", "name", "q1", "language", "eql", "query", "x", "owner", "a",
                        "visibility", "private", "hits", 1, "lastRun", "x", "duration", "1s",
                        "schedule", "手动", "mitre", List.of(), "tags", List.of()))));
        when(repo.findByTenantIdAndKindOrderBySeqAsc(TENANT, "query_example")).thenReturn(rows("query_example", List.of(
                m("id", "ex-1", "name", "e1", "language", "eql", "query", "y", "mitre", List.of(), "summary", "s"))));

        Map<String, Object> resp = service.huntingQueries();
        assertThat(resp.get("queries")).isInstanceOf(List.class);
        assertThat(resp.get("examples")).isInstanceOf(List.class);
        assertThat((List<?>) resp.get("fieldGroups")).hasSize(3);
        assertThat((List<?>) resp.get("languages")).hasSize(5);
        assertThat(resp.get("result")).isInstanceOf(Map.class);
    }
}
