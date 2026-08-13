package com.dlp.platform.compliance.api;

import com.dlp.platform.compliance.service.ComplianceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link ComplianceController} 单元测试（standalone MockMvc + Mockito）。
 * 覆盖 /api/compliance/dashboard 与 /api/compliance/reports 两端点。
 */
class ComplianceControllerTest {

    private ComplianceService service;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        service = mock(ComplianceService.class);
        mvc = MockMvcBuilders.standaloneSetup(new ComplianceController(service)).build();
    }

    @Test
    void dashboardReturnsResponse() throws Exception {
        when(service.getDashboard())
                .thenReturn(new DashboardResponse("t1", Map.of("complianceRate", 0.95), 123L));
        mvc.perform(get("/api/compliance/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value("t1"))
                .andExpect(jsonPath("$.generatedAt").value(123))
                .andExpect(jsonPath("$.metrics.complianceRate").value(0.95));
        verify(service).getDashboard();
    }

    @Test
    void reportsReturnsResponse() throws Exception {
        when(service.generateReport()).thenReturn(new ReportResponse("obj-1", 1024L, null));
        mvc.perform(post("/api/compliance/reports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectRef").value("obj-1"))
                .andExpect(jsonPath("$.bytes").value(1024))
                .andExpect(jsonPath("$.generatedAt").exists());
        verify(service).generateReport();
    }
}
