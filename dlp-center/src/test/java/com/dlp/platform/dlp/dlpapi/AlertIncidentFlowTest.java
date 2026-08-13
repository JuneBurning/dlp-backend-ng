package com.dlp.platform.dlp.dlpapi;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.common.storage.TimeSeriesStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 告警与事件闭环全链路测试（dlp-center 端）：alert-rules / alerts / alert-workflow /
 * incidents / evidence-center / dashboard。H2 PostgreSQL 模式 + in-mem store 兜底。
 */
@SpringBootTest
@AutoConfigureMockMvc
class AlertIncidentFlowTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TimeSeriesStore timeSeriesStore;

    private static org.springframework.http.HttpHeaders headers() {
        org.springframework.http.HttpHeaders h = new org.springframework.http.HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.add(ApiConstants.HEADER_TENANT_ID, "t-default");
        return h;
    }

    private static final org.springframework.http.HttpHeaders HEADERS = headers();

    // ===== alert-rules =====

    @Test
    void alertRules_list_seedRules_returnsCodeZero() throws Exception {
        mvc.perform(get("/api/dlp/alert-rules").headers(HEADERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(8)))
                .andExpect(jsonPath("$.data.items[0].name").exists())
                .andExpect(jsonPath("$.data.stats.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(8)));
    }

    @Test
    void alertRules_detail_seed_returnsRule() throws Exception {
        mvc.perform(get("/api/dlp/alert-rules/ar-1").headers(HEADERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value("财务数据外发聚合告警"))
                .andExpect(jsonPath("$.data.conditionGroup.logic").value("AND"));
    }

    @Test
    void alertRules_fullCycle_createUpdateToggleDelete() throws Exception {
        String id = com.jayway.jsonpath.JsonPath.parse(
                mvc.perform(post("/api/dlp/alert-rules").headers(HEADERS)
                                .content("{\"name\":\"测试告警规则\",\"type\":\"aggregation\","
                                        + "\"severity\":\"high\",\"lifecycle\":\"draft\","
                                        + "\"enabled\":true,\"sources\":[\"dlp\"],\"tags\":[\"x\"],"
                                        + "\"conditionGroup\":{\"logic\":\"AND\",\"conditions\":[]},"
                                        + "\"actions\":[],\"scope\":{},\"governance\":{},"
                                        + "\"threshold\":{\"count\":3},\"timeWindow\":{\"unit\":\"hours\",\"value\":1},"
                                        + "\"mitreMappings\":[],\"validation\":{}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").exists())
                .andReturn().getResponse().getContentAsString()
        ).read("$.data.id");

        mvc.perform(put("/api/dlp/alert-rules/" + id).headers(HEADERS)
                        .content("{\"name\":\"测试告警规则-改\",\"severity\":\"critical\"}"))
                .andExpect(jsonPath("$.data.success").value(true));

        mvc.perform(put("/api/dlp/alert-rules/" + id + "/toggle").headers(HEADERS)
                        .content("{\"enabled\":false}"))
                .andExpect(jsonPath("$.data.enabled").value(false));

        mvc.perform(put("/api/dlp/alert-rules/" + id + "/lifecycle").headers(HEADERS)
                        .content("{\"lifecycle\":\"published\"}"))
                .andExpect(jsonPath("$.data.lifecycle").value("published"));

        mvc.perform(post("/api/dlp/alert-rules/" + id + "/test").headers(HEADERS)
                        .content("{\"timeRange\":\"24h\"}"))
                .andExpect(jsonPath("$.data.estimatedAlerts").isNumber());

        mvc.perform(get("/api/dlp/alert-rules/" + id + "/versions").headers(HEADERS))
                .andExpect(jsonPath("$.data[0].version").exists());

        mvc.perform(post("/api/dlp/alert-rules/" + id + "/rollback").headers(HEADERS)
                        .content("{\"version\":1}"))
                .andExpect(jsonPath("$.data.id").value(id));

        mvc.perform(delete("/api/dlp/alert-rules/" + id).headers(HEADERS))
                .andExpect(jsonPath("$.data.success").value(true));
    }

    @Test
    void alertRules_seedVersions_ar1_hasTwo() throws Exception {
        mvc.perform(get("/api/dlp/alert-rules/ar-1/versions").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()", org.hamcrest.Matchers.greaterThanOrEqualTo(2)));
    }

    @Test
    void alertRules_batchToggleAndDelete() throws Exception {
        mvc.perform(put("/api/dlp/alert-rules/batch/toggle").headers(HEADERS)
                        .content("{\"ids\":[\"ar-3\"],\"enabled\":false}"))
                .andExpect(jsonPath("$.data.success").value(1));

        mvc.perform(post("/api/dlp/alert-rules/batch/delete").headers(HEADERS)
                        .content("{\"ids\":[\"ar-7\"]}"))
                .andExpect(jsonPath("$.data.success").value(1));
    }

    @Test
    void alertRules_export_returnsData() throws Exception {
        mvc.perform(post("/api/dlp/alert-rules/export").headers(HEADERS)
                        .content("{\"ids\":[\"ar-1\"]}"))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.data[0].name").value("财务数据外发聚合告警"));
    }

    @Test
    void alertRules_import_oneImported() throws Exception {
        mvc.perform(post("/api/dlp/alert-rules/import").headers(HEADERS)
                        .content("{\"rules\":[{\"name\":\"导入规则\",\"type\":\"suppression\","
                                + "\"severity\":\"low\",\"lifecycle\":\"draft\",\"enabled\":false}]}"))
                .andExpect(jsonPath("$.data.imported").value(1));
    }

    // ===== alerts + alert-workflow =====

    @Test
    void alerts_list_seed_returnsCodeZero() throws Exception {
        mvc.perform(get("/api/dlp/alerts").headers(HEADERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(16)))
                .andExpect(jsonPath("$.data.items[0].title").exists());
    }

    @Test
    void alerts_detail_al1_returnsAlert() throws Exception {
        mvc.perform(get("/api/dlp/alerts/al-1").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.title").value("财务报表通过邮件外发"));
    }

    @Test
    void alerts_updateStatus_toInvestigating() throws Exception {
        mvc.perform(put("/api/dlp/alerts/al-11/status").headers(HEADERS)
                        .content("{\"status\":\"investigating\"}"))
                .andExpect(jsonPath("$.data.status").value("investigating"));
    }

    @Test
    void alerts_batch_close() throws Exception {
        mvc.perform(post("/api/dlp/alerts/batch").headers(HEADERS)
                        .content("{\"ids\":[\"al-12\"],\"action\":\"close\"}"))
                .andExpect(jsonPath("$.data.success").value(1));
    }

    @Test
    void alertWorkflow_workbench_returnsAllSections() throws Exception {
        mvc.perform(get("/api/dlp/alerts/workbench").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.slaStats.mttd").exists())
                .andExpect(jsonPath("$.data.myAlerts").isArray())
                .andExpect(jsonPath("$.data.teamWorkload").isArray());
    }

    @Test
    void alertWorkflow_slaStats_returnsMetrics() throws Exception {
        mvc.perform(get("/api/dlp/alerts/sla-stats").headers(HEADERS))
                .andExpect(jsonPath("$.data.mttd").isNumber())
                .andExpect(jsonPath("$.data.disposalRate").isNumber());
    }

    @Test
    void alertWorkflow_groups_listAndDetail() throws Exception {
        mvc.perform(get("/api/dlp/alerts/groups").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)))
                .andExpect(jsonPath("$.data.stats.totalGroups").exists());

        mvc.perform(get("/api/dlp/alerts/groups/ag-1").headers(HEADERS))
                .andExpect(jsonPath("$.data.title").value("财务数据外发告警组"))
                .andExpect(jsonPath("$.data.members").isArray());
    }

    @Test
    void alertWorkflow_assignTransferTimelineCommentClose() throws Exception {
        mvc.perform(post("/api/dlp/alerts/al-3/assign").headers(HEADERS)
                        .content("{\"assignee\":\"李四\"}"))
                .andExpect(jsonPath("$.data.success").value(true));

        mvc.perform(post("/api/dlp/alerts/al-3/transfer").headers(HEADERS)
                        .content("{\"transferTo\":\"王五\",\"reason\":\"测试转派\"}"))
                .andExpect(jsonPath("$.data.success").value(true));

        mvc.perform(get("/api/dlp/alerts/al-3/timeline").headers(HEADERS))
                .andExpect(jsonPath("$.data.items").isArray());

        mvc.perform(post("/api/dlp/alerts/al-3/comments").headers(HEADERS)
                        .content("{\"content\":\"测试评论\",\"mentions\":[]}"))
                .andExpect(jsonPath("$.data.content").value("测试评论"));

        mvc.perform(post("/api/dlp/alerts/al-3/close").headers(HEADERS)
                        .content("{\"summary\":\"已处置\",\"rootCause\":\"测试\",\"steps\":\"1.测试\","
                                + "\"conclusion\":\"resolved\",\"ticketId\":\"T-9001\"}"))
                .andExpect(jsonPath("$.data.success").value(true));
    }

    // ===== incidents =====

    @Test
    void incidents_list_seed_returnsCodeZero() throws Exception {
        mvc.perform(get("/api/dlp/incidents").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(5)));
    }

    @Test
    void incidents_detail_ic1_returnsIncident() throws Exception {
        mvc.perform(get("/api/dlp/incidents/ic-1").headers(HEADERS))
                .andExpect(jsonPath("$.data.title").value("财务数据外发事件"));
    }

    @Test
    void incidents_manualCreate_assign_status_alerts() throws Exception {
        String id = com.jayway.jsonpath.JsonPath.parse(
                mvc.perform(post("/api/dlp/incidents").headers(HEADERS)
                                .content("{\"title\":\"测试事件\",\"severity\":\"high\",\"description\":\"手动建案\"}"))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.id").exists())
                .andReturn().getResponse().getContentAsString()
        ).read("$.data.id");

        mvc.perform(post("/api/dlp/incidents/" + id + "/assign").headers(HEADERS)
                        .content("{\"assignee\":\"李四\"}"))
                .andExpect(jsonPath("$.data.success").value(true));

        mvc.perform(post("/api/dlp/incidents/" + id + "/status").headers(HEADERS)
                        .content("{\"status\":\"resolved\"}"))
                .andExpect(jsonPath("$.data.success").value(true));
    }

    @Test
    void incidents_createFromAlerts_aggregates() throws Exception {
        mvc.perform(post("/api/dlp/incidents").headers(HEADERS)
                        .content("{\"alertIds\":[\"al-1\",\"al-2\"],\"title\":\"聚合事件\"}"))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.title").value("聚合事件"));

        mvc.perform(get("/api/dlp/incidents/ic-1/alerts").headers(HEADERS))
                .andExpect(jsonPath("$.data.items").isArray());
    }

    // ===== evidence-center =====

    @Test
    void evidence_list_seed_returnsCodeZero() throws Exception {
        mvc.perform(get("/api/dlp/evidence-center").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(10)))
                .andExpect(jsonPath("$.data.stats.total").exists());
    }

    @Test
    void evidence_detail_ev1_returnsChainOfCustody() throws Exception {
        mvc.perform(get("/api/dlp/evidence-center/ev-1").headers(HEADERS))
                .andExpect(jsonPath("$.data.title").value("财务报表.xlsx（证据）"))
                .andExpect(jsonPath("$.data.chainOfCustody").isArray());
    }

    @Test
    void evidence_batch_archive() throws Exception {
        mvc.perform(post("/api/dlp/evidence-center/batch").headers(HEADERS)
                        .content("{\"action\":\"archive\",\"ids\":[\"ev-4\"]}"))
                .andExpect(jsonPath("$.data.success").value(true))
                .andExpect(jsonPath("$.data.count").value(1));
    }

    // ===== dashboard =====

    @Test
    void dashboard_stats_returnsCounts() throws Exception {
        mvc.perform(get("/api/dlp/dashboard").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.criticalAlerts").isNumber())
                .andExpect(jsonPath("$.data.activeIncidents").isNumber());
    }

    @Test
    void dashboard_alertTrend_returnsArray() throws Exception {
        mvc.perform(get("/api/dlp/dashboard/alert-trend?days=7").headers(HEADERS))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(7));
    }

    @Test
    void dashboard_alertTrend_readsFromTimeSeriesStore() throws Exception {
        // 写一条"今天"的 critical 时序点（种子告警均在 7 月，不在最近 7 天窗口内），
        // 验证仪表盘趋势从 TimeSeriesStore 读取而非 dlp_alerts 聚合。
        timeSeriesStore.write("t-default", "alerts",
                Map.of("severity", "critical", "alertId", "ts-test-1", "ruleId", "r", "domain", "dlp"),
                Instant.now());
        mvc.perform(get("/api/dlp/dashboard/alert-trend?days=7").headers(HEADERS))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(7))
                // 最后一项=今天，critical >= 1（来自刚写入的 TimeSeriesStore 点）
                .andExpect(jsonPath("$.data[6].critical", org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    void dashboard_alertDistribution_readsFromTimeSeriesStore() throws Exception {
        // 写一条 low 时序点，验证分布从 TimeSeriesStore 维度聚合读取
        timeSeriesStore.write("t-default", "alerts",
                Map.of("severity", "low", "alertId", "ts-test-2", "ruleId", "r", "domain", "dlp"),
                Instant.now());
        mvc.perform(get("/api/dlp/dashboard/alert-distribution").headers(HEADERS))
                .andExpect(jsonPath("$.data").isArray())
                // data[3] = low，计数 >= 1（来自 TimeSeriesStore，可能含回填的种子 low 告警）
                .andExpect(jsonPath("$.data[3].count", org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
    }

    @Test
    void dashboard_alertDistribution_returnsArray() throws Exception {
        mvc.perform(get("/api/dlp/dashboard/alert-distribution").headers(HEADERS))
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    void dashboard_health_returnsMetrics() throws Exception {
        mvc.perform(get("/api/dlp/dashboard/health").headers(HEADERS))
                .andExpect(jsonPath("$.data.agentOnlineRate").isNumber());
    }
}
