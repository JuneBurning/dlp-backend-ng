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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 数据发现菜单全链路测试：数据流/分类/检测规则/扫描规则包/资产/敏感扫描。
 * 数据流=GraphStore；分类/检测规则/扫描规则包/敏感扫描任务=JPA；测试=PolicyRuleMatcher；
 * 敏感扫描证据=ObjectStore；血缘=GraphStore；状态变更=EventBus。
 */
@SpringBootTest
@AutoConfigureMockMvc
class DataDiscoveryFlowTest {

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
    void dataFlow_endpoints() throws Exception {
        mvc.perform(get("/api/dlp/data-flow/overview").headers(H)).andExpect(jsonPath("$.data.totalFlow").exists());
        mvc.perform(get("/api/dlp/data-flow/sankey").headers(H)).andExpect(jsonPath("$.data.nodes").isArray());
        mvc.perform(get("/api/dlp/data-flow/channels").headers(H)).andExpect(jsonPath("$.data.channels").isArray());
        mvc.perform(get("/api/dlp/data-flow/risk-paths").headers(H)).andExpect(jsonPath("$.data.nodes").isArray());
        mvc.perform(get("/api/dlp/data-flow/file-trace").headers(H)).andExpect(jsonPath("$.data.items").isArray());
    }

    @Test
    void classification_crudAndStats() throws Exception {
        mvc.perform(get("/api/dlp/classification/categories").headers(H))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(6)));
        mvc.perform(get("/api/dlp/classification/labels").headers(H))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(6)));
        mvc.perform(get("/api/dlp/classification/stats").headers(H))
                .andExpect(jsonPath("$.data.totalLabels").exists());
        mvc.perform(post("/api/dlp/classification/preview").headers(H).content("{\"ruleIds\":[\"dr-1\"]}"))
                .andExpect(jsonPath("$.data.sensitivity").exists());
    }

    @Test
    void detectionRules_listGroupsTest() throws Exception {
        mvc.perform(get("/api/dlp/detection-rules").headers(H))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(8)));
        mvc.perform(get("/api/dlp/detection-rules/groups").headers(H)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(post("/api/dlp/detection-rules/test").headers(H)
                        .content("{\"ruleId\":\"dr-1\",\"testText\":\"身份证号 110101199003071234\"}"))
                .andExpect(jsonPath("$.data.matched").isBoolean());
    }

    @Test
    void scanRules_listTestExportDiff() throws Exception {
        mvc.perform(get("/api/dlp/scan-rules/packs").headers(H))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(3)));
        mvc.perform(get("/api/dlp/scan-rules/packs/rp-1").headers(H)).andExpect(jsonPath("$.data.name").exists());
        mvc.perform(post("/api/dlp/scan-rules/packs/rp-1/test").headers(H).content("{\"sampleText\":\"身份证号 110101199003071234\"}"))
                .andExpect(jsonPath("$.data.confidence").isNumber());
        mvc.perform(get("/api/dlp/scan-rules/packs/rp-1/diff?leftVersion=0.9&rightVersion=1.2").headers(H))
                .andExpect(jsonPath("$.data.changes").isArray());
    }

    @Test
    void assets_listAndContext() throws Exception {
        mvc.perform(get("/api/dlp/assets").headers(H)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/assets/software/catalog").headers(H)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/assets/app-control/policies").headers(H)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/assets/a-1/context").headers(H)).andExpect(jsonPath("$.data.coverage").exists());
    }

    @Test
    void sensitiveScan_tasksFindingsLibraryInsight() throws Exception {
        mvc.perform(get("/api/dlp/sensitive-scan/tasks").headers(H))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(4)));
        mvc.perform(get("/api/dlp/sensitive-scan/tasks/st-1").headers(H)).andExpect(jsonPath("$.data.name").exists());
        mvc.perform(get("/api/dlp/sensitive-scan/tasks/st-1/findings").headers(H)).andExpect(jsonPath("$.data.list").isArray());
        mvc.perform(get("/api/dlp/sensitive-scan/findings/library").headers(H)).andExpect(jsonPath("$.data.list").isArray());
        mvc.perform(get("/api/dlp/sensitive-scan/findings/library/summary").headers(H)).andExpect(jsonPath("$.data.total").exists());
        mvc.perform(get("/api/dlp/sensitive-scan/findings/sf-1/insight").headers(H)).andExpect(jsonPath("$.data.explanation").exists());
        mvc.perform(post("/api/dlp/sensitive-scan/tasks/st-2/start").headers(H)).andExpect(jsonPath("$.data.status").exists());
        mvc.perform(post("/api/dlp/sensitive-scan/findings/sf-1/remediation").headers(H).content("{\"actionId\":\"remediate-block\"}"))
                .andExpect(jsonPath("$.data.success").value(true));
    }
}
