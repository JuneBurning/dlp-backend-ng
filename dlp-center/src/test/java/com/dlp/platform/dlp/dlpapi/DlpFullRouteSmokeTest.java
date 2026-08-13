package com.dlp.platform.dlp.dlpapi;

import com.dlp.platform.common.api.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * DLP 路由冒烟测试：对每个已实现模块各打 1 个代表端点，验证信封/路由/中间件接线一致。
 * dlp-center 端（X-Tenant-Id；经网关的端到端见 gateway-service 测试 + Phase K 真机 E2E）。
 */
@SpringBootTest
@AutoConfigureMockMvc
class DlpFullRouteSmokeTest {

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
    void everyModule_representativeEndpoint_returnsCodeZero() throws Exception {
        ResultMatcher codeZero = jsonPath("$.code").value(0);
        // 策略中心
        mvc.perform(get("/api/dlp/policies").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 事件中心
        mvc.perform(get("/api/dlp/events").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 通道监控（设备审计）
        mvc.perform(get("/api/dlp/audit/device").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 通道监控（文件审计时间线）
        mvc.perform(get("/api/dlp/audit/file").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 合规报表（模板）
        mvc.perform(get("/api/dlp/reports/templates").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 合规报表（SLA）
        mvc.perform(get("/api/dlp/reports/sla-stats").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 部门树
        mvc.perform(get("/api/dlp/org/departments").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 外部报送
        mvc.perform(get("/api/dlp/reports/external-submission").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 数据发现·数据流（GraphStore）
        mvc.perform(get("/api/dlp/data-flow/overview").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 数据发现·分类（JPA）
        mvc.perform(get("/api/dlp/classification/categories").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 数据发现·检测规则（JPA）
        mvc.perform(get("/api/dlp/detection-rules").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 数据发现·扫描规则包（JPA）
        mvc.perform(get("/api/dlp/scan-rules/packs").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 数据发现·资产（JPA+静态）
        mvc.perform(get("/api/dlp/assets").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
        // 数据发现·敏感扫描（JPA+ObjectStore+GraphStore）
        mvc.perform(get("/api/dlp/sensitive-scan/tasks").headers(H)).andExpect(status().isOk()).andExpect(codeZero);
    }
}
