package com.dlp.platform.dlp.dlpapi;

import com.dlp.platform.common.api.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * DLP 事件全链路测试（dlp-center 端）：list/detail/update/batch/batch-action/
 * workbench/close + ai-evidence-analysis。事件源 = AlertStore（ES）；工作台=ObjectStore；AI=VectorStore。
 */
@SpringBootTest
@AutoConfigureMockMvc
class DlpEventFlowTest {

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
    void list_seededEvents_returnsCodeZero() throws Exception {
        mvc.perform(get("/api/dlp/events").headers(H))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(8)))
                .andExpect(jsonPath("$.data.items[0].id").exists())
                .andExpect(jsonPath("$.data.stats.total").value(greaterThanOrEqualTo(8)));
    }

    @Test
    void detail_existingSeed_returnsEvent() throws Exception {
        mvc.perform(get("/api/dlp/events/e-001").headers(H))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.title").value("财务报表外发告警"))
                .andExpect(jsonPath("$.data.severity").value("high"));
    }

    @Test
    void update_investigate_succeeds() throws Exception {
        mvc.perform(put("/api/dlp/events/e-003").headers(H).content("{\"action\":\"investigate\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(true));
    }

    @Test
    void batch_close_returnsCount() throws Exception {
        mvc.perform(post("/api/dlp/events/batch").headers(H)
                        .content("{\"action\":\"close\",\"ids\":[\"e-005\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.count").value(1));
    }

    @Test
    void batchAction_returnsSucceededFailed() throws Exception {
        mvc.perform(post("/api/dlp/events/batch-action").headers(H)
                        .content("{\"action\":\"close\",\"ids\":[\"e-006\",\"e-nonexistent\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.succeededCount").value(1))
                .andExpect(jsonPath("$.data.failedCount").value(1));
    }

    @Test
    void workbench_returnsEvidence() throws Exception {
        mvc.perform(get("/api/dlp/events/e-001/workbench").headers(H))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.evidence").isArray())
                .andExpect(jsonPath("$.data.relatedEvents").isArray());
    }

    @Test
    void close_withResolution_succeeds() throws Exception {
        mvc.perform(post("/api/dlp/events/e-002/close").headers(H)
                        .content("{\"resolution\":\"true_positive\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(true));
    }

    @Test
    void aiEvidenceAnalysis_returnsVerdict() throws Exception {
        mvc.perform(get("/api/dlp/events/e-005/ai-evidence-analysis").headers(H))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verdict").exists())
                .andExpect(jsonPath("$.data.recommendedDecision").exists());
    }
}
