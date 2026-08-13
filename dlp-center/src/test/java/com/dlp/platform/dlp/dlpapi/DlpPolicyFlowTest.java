package com.dlp.platform.dlp.dlpapi;

import com.dlp.platform.common.api.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * DLP 策略全链路测试（dlp-center 端）：list/detail/create/update/enable/disable/
 * publish/versions/clone/batch-status/delete + simulate 回放。
 * dlp-center 走 X-Tenant-Id（经网关注入；测试直接带头）。
 */
@SpringBootTest
@AutoConfigureMockMvc
class DlpPolicyFlowTest {

    @Autowired
    private MockMvc mvc;

    private static final org.springframework.http.HttpHeaders HEADERS = headers();

    private static org.springframework.http.HttpHeaders headers() {
        org.springframework.http.HttpHeaders h = new org.springframework.http.HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.add(ApiConstants.HEADER_TENANT_ID, "t-default");
        return h;
    }

    @Test
    void list_seedPolicies_returnsCodeZero() throws Exception {
        mvc.perform(get("/api/dlp/policies").headers(HEADERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(8)))
                .andExpect(jsonPath("$.data.list[0].policyName").exists())
                .andExpect(jsonPath("$.data.stats.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(8)));
    }

    @Test
    void detail_existingSeed_returnsPolicy() throws Exception {
        mvc.perform(get("/api/dlp/policies/p-001").headers(HEADERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.policyName").value("财务数据外发防护"));
    }

    @Test
    void create_update_enable_disable_publish_clone_delete_fullCycle() throws Exception {
        // create
        String id = com.jayway.jsonpath.JsonPath.parse(
                mvc.perform(post("/api/dlp/policies").headers(HEADERS)
                                .content("{\"policyName\":\"测试策略\",\"policyType\":\"data_security\","
                                        + "\"policyMode\":\"block\",\"priority\":88}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn().getResponse().getContentAsString()
        ).read("$.data.id");

        // update
        mvc.perform(put("/api/dlp/policies/" + id).headers(HEADERS)
                        .content("{\"policyName\":\"测试策略-改\",\"priority\":95}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.policyName").value("测试策略-改"));

        // disable -> enable
        mvc.perform(put("/api/dlp/policies/" + id + "/disable").headers(HEADERS))
                .andExpect(jsonPath("$.data.status").value(0));
        mvc.perform(put("/api/dlp/policies/" + id + "/enable").headers(HEADERS))
                .andExpect(jsonPath("$.data.status").value(1));

        // publish -> 版本递增
        mvc.perform(post("/api/dlp/policies/" + id + "/publish").headers(HEADERS)
                        .content("{\"changeLog\":\"发布v1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(2));

        // versions
        mvc.perform(get("/api/dlp/policies/" + id + "/versions").headers(HEADERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        // clone
        mvc.perform(post("/api/dlp/policies/" + id + "/clone").headers(HEADERS)
                        .content("{\"policyName\":\"克隆策略\"}"))
                .andExpect(jsonPath("$.data.policyName").value("克隆策略"));

        // batch-status
        mvc.perform(post("/api/dlp/policies/batch-status").headers(HEADERS)
                        .content("{\"ids\":[\"" + id + "\"],\"targetStatus\":\"disabled\"}"))
                .andExpect(jsonPath("$.data.success").value(1));

        // export (JSON)
        mvc.perform(get("/api/dlp/policies/" + id + "/export").headers(HEADERS))
                .andExpect(jsonPath("$.data.policy.policyName").exists());

        // action-context
        mvc.perform(get("/api/dlp/policies/" + id + "/action-context").headers(HEADERS))
                .andExpect(jsonPath("$.data.policyRows").exists());

        // templates
        mvc.perform(get("/api/dlp/policies/templates").headers(HEADERS))
                .andExpect(jsonPath("$.data.total").value(6));

        // delete
        mvc.perform(delete("/api/dlp/policies/" + id).headers(HEADERS))
                .andExpect(jsonPath("$.data.success").value(true));
    }

    @Test
    void simulate_replayProducesHits() throws Exception {
        // p-001 dataCategory=财务数据 → 关键词"财务" → 命中样本
        String resp = mvc.perform(post("/api/dlp/policies/p-001/simulate").headers(HEADERS)
                        .content("{\"datasetType\":\"sample\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("completed"))
                .andReturn().getResponse().getContentAsString();
        String taskId = com.jayway.jsonpath.JsonPath.parse(resp).read("$.data.taskId");

        mvc.perform(get("/api/dlp/policies/p-001/simulate/" + taskId + "/report").headers(HEADERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hitCount").isNumber())
                .andExpect(jsonPath("$.data.hits").isArray());
    }
}
