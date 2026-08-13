package com.dlp.platform.dlp.dlpapi;

import com.dlp.platform.common.api.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 合规报表全链路测试：templates/generate/history/subscriptions CRUD/sla-stats/external-submission。 */
@SpringBootTest
@AutoConfigureMockMvc
class ComplianceReportFlowTest {

    @Autowired
    private MockMvc mvc;

    private static org.springframework.http.HttpHeaders headers() {
        org.springframework.http.HttpHeaders h = new org.springframework.http.HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.add(ApiConstants.HEADER_TENANT_ID, "t-default");
        return h;
    }

    private static final org.springframework.http.HttpHeaders H = headers();

    @Test
    void templates_returnsItems() throws Exception {
        mvc.perform(get("/api/dlp/reports/templates").headers(H))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(6)));
    }

    @Test
    void generate_andJobStatus() throws Exception {
        String resp = mvc.perform(post("/api/dlp/reports/generate").headers(H)
                        .content("{\"templateId\":\"tpl-1\",\"format\":\"PDF\"}"))
                .andExpect(jsonPath("$.data.jobId").exists())
                .andReturn().getResponse().getContentAsString();
        String jobId = com.jayway.jsonpath.JsonPath.parse(resp).read("$.data.jobId");
        mvc.perform(get("/api/dlp/reports/generate/" + jobId).headers(H))
                .andExpect(jsonPath("$.data.status").value("completed"))
                .andExpect(jsonPath("$.data.downloadUrl").exists());
    }

    @Test
    void history_returnsItems() throws Exception {
        mvc.perform(get("/api/dlp/reports/history").headers(H))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)));
    }

    @Test
    void subscriptions_crud() throws Exception {
        mvc.perform(get("/api/dlp/reports/subscriptions").headers(H))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(2)));
        String resp = mvc.perform(post("/api/dlp/reports/subscriptions").headers(H)
                        .content("{\"templateId\":\"tpl-2\",\"cron\":\"0 0 * * 1\",\"recipients\":[\"a@corp\"],\"format\":\"PDF\"}"))
                .andExpect(jsonPath("$.data.id").exists())
                .andReturn().getResponse().getContentAsString();
        String id = com.jayway.jsonpath.JsonPath.parse(resp).read("$.data.id");
        mvc.perform(put("/api/dlp/reports/subscriptions/" + id).headers(H).content("{\"enabled\":false}"))
                .andExpect(jsonPath("$.data.success").value(true));
        mvc.perform(delete("/api/dlp/reports/subscriptions/" + id).headers(H))
                .andExpect(jsonPath("$.data.success").value(true));
    }

    @Test
    void slaStats_andExternalSubmission() throws Exception {
        mvc.perform(get("/api/dlp/reports/sla-stats").headers(H))
                .andExpect(jsonPath("$.data.summary.totalAlerts").isNumber())
                .andExpect(jsonPath("$.data.trend").isArray());
        mvc.perform(get("/api/dlp/reports/external-submission").headers(H))
                .andExpect(jsonPath("$.data.bootstrapReady").value(true));
    }
}
