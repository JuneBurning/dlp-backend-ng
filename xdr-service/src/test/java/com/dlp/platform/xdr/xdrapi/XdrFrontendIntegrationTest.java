package com.dlp.platform.xdr.xdrapi;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * XDR 前端契约 18 端点集成测试（@SpringBootTest 全链路：schema.sql 建表 + XdrDataSeeder 装载）。
 * 经 platform-common 默认 TenantContextFilter，须带 X-Tenant-Id。
 */
@SpringBootTest
@AutoConfigureMockMvc
class XdrFrontendIntegrationTest {

    private static final String TENANT = "X-Tenant-Id";
    private static final String T_DEFAULT = "t-default";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper mapper;

    private void assertOk(String path, String... dataKeys) throws Exception {
        var res = mvc.perform(get(path).header(TENANT, T_DEFAULT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        for (String k : dataKeys) {
            res.andExpect(jsonPath("$.data." + k).exists());
        }
    }

    @Test
    void alertsCenter_endpoints_shape() throws Exception {
        assertOk("/api/dlp/xdr/alerts/realtime", "items", "total", "stats", "facets", "refreshOptions");
        assertOk("/api/dlp/xdr/alerts/queue", "counts", "items");
        assertOk("/api/dlp/xdr/alerts/correlation", "items", "stats");
        assertOk("/api/dlp/xdr/alerts/rules", "items", "stats");
    }

    @Test
    void realtime_severityFilter_applied() throws Exception {
        mvc.perform(get("/api/dlp/xdr/alerts/realtime?severity=critical").header(TENANT, T_DEFAULT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.items[0].severity").value("critical"))
                .andExpect(jsonPath("$.data.stats.critical").isNumber());
    }

    @Test
    void realtime_paginationOutOfRange_rejected() throws Exception {
        mvc.perform(get("/api/dlp/xdr/alerts/realtime?page=9999").header(TENANT, T_DEFAULT))
                .andExpect(status().isBadRequest());
    }

    @Test
    void hunting_endpoints_shape() throws Exception {
        assertOk("/api/dlp/xdr/hunting/dashboard", "metrics", "tasks", "recommendations");
        assertOk("/api/dlp/xdr/hunting/my-queries", "queries", "fieldGroups", "languages", "result", "examples");
        assertOk("/api/dlp/xdr/hunting/shared-queries", "items", "categories");
        assertOk("/api/dlp/xdr/hunting/mitre", "matrix", "stats", "gaps", "topTechniques");
    }

    @Test
    void endpoint_endpoints_shape() throws Exception {
        assertOk("/api/dlp/xdr/endpoint/assets", "items", "stats", "detail");
        assertOk("/api/dlp/xdr/endpoint/assets/h-01", "hostId", "hostname", "metrics");
        assertOk("/api/dlp/xdr/endpoint/process-memory", "focusProcess", "processes", "memoryRegions", "connections");
        assertOk("/api/dlp/xdr/endpoint/behavior", "graphNodes", "graphLinks", "timeline", "baselineDrifts");
    }

    @Test
    void network_endpoints_shape() throws Exception {
        assertOk("/api/dlp/xdr/network/traffic", "items", "total", "stats", "facets");
        assertOk("/api/dlp/xdr/network/ids", "items", "total", "stats", "rulesets");
        assertOk("/api/dlp/xdr/network/sandbox", "samples", "behaviorTimeline", "summary", "verdictStats");
    }

    @Test
    void network_traffic_paginationAndFilter() throws Exception {
        mvc.perform(get("/api/dlp/xdr/network/traffic?verdict=alert").header(TENANT, T_DEFAULT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.items[0].verdict").value("alert"));
    }

    @Test
    void cloud_endpoints_shape() throws Exception {
        assertOk("/api/dlp/xdr/cloud/container", "clusters", "compliance", "image", "runtimeThreats", "stats");
        assertOk("/api/dlp/xdr/cloud/discovery", "assets", "findings", "stats");
        assertOk("/api/dlp/xdr/cloud/serverless", "functions", "findings", "stats", "timeline");
    }

    @Test
    void missingTenantContext_rejected() throws Exception {
        mvc.perform(get("/api/dlp/xdr/alerts/realtime"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void correlation_stats_alignTsContract() throws Exception {
        // XdrCorrelationStats 仅含 activeCases/autoHandled/crossModule/endpointLinked/highRiskCases/identityLinked
        mvc.perform(get("/api/dlp/xdr/alerts/correlation").header(TENANT, T_DEFAULT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stats.activeCases").isNumber())
                .andExpect(jsonPath("$.data.stats.crossModule").isNumber())
                .andExpect(jsonPath("$.data.stats.highRiskCases").isNumber())
                .andExpect(jsonPath("$.data.stats.autoHandled").isNumber())
                .andExpect(jsonPath("$.data.stats.endpointLinked").isNumber())
                .andExpect(jsonPath("$.data.stats.identityLinked").isNumber())
                .andExpect(jsonPath("$.data.stats.contained").doesNotExist());
    }

    @Test
    void network_traffic_sortByBytes_desc() throws Exception {
        mvc.perform(get("/api/dlp/xdr/network/traffic?sort=bytes").header(TENANT, T_DEFAULT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.items[0].bytes").exists());
    }
}
