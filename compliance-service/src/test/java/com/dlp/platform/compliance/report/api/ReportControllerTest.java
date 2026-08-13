package com.dlp.platform.compliance.report.api;

import com.dlp.platform.compliance.report.service.ReportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link ReportController} 单元测试（standalone MockMvc + Mockito）。
 * 覆盖全部 8 个端点：templates / generate / jobStatus / history / subscriptions(GET,POST,PUT,DELETE)。
 */
class ReportControllerTest {

    private ReportService service;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        service = mock(ReportService.class);
        mvc = MockMvcBuilders.standaloneSetup(new ReportController(service)).build();
    }

    @Test
    void templatesReturnsList() throws Exception {
        when(service.listTemplates(anyString())).thenReturn(List.of(
                new ReportApi.ReportTemplate("t1", "name", "desc", "cat",
                        List.of(), "2026-01-01", List.of("pdf"), 5)));
        mvc.perform(get("/api/dlp/reports/templates").param("category", "cat"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("t1"));
    }

    @Test
    void generateReturnsJobId() throws Exception {
        when(service.generate(any())).thenReturn("job-1");
        mvc.perform(post("/api/dlp/reports/generate")
                        .contentType("application/json")
                        .content("{\"templateId\":\"t1\",\"format\":\"pdf\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.jobId").value("job-1"));
        verify(service).generate(any());
    }

    @Test
    void jobStatusReturnsJob() throws Exception {
        when(service.getJobStatus("job-1")).thenReturn(
                new ReportApi.ReportJob("job-1", "pending", 0, null, "t1", "pdf", null));
        mvc.perform(get("/api/dlp/reports/generate/job-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.jobId").value("job-1"))
                .andExpect(jsonPath("$.data.status").value("pending"));
    }

    @Test
    void historyReturnsMap() throws Exception {
        when(service.listHistory(any(), any(), any()))
                .thenReturn(Map.of("items", List.of(), "total", 0));
        mvc.perform(get("/api/dlp/reports/history").param("page", "1").param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void subscriptionsGetReturnsList() throws Exception {
        when(service.listSubscriptions()).thenReturn(List.of(
                new ReportApi.ReportSubscription("s1", "t1", "name", "0 0 * * *", "daily",
                        List.of("a@b.c"), "pdf", true, "2026-01-01", null, null)));
        mvc.perform(get("/api/dlp/reports/subscriptions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("s1"));
    }

    @Test
    void subscriptionsCreateReturnsSubscription() throws Exception {
        when(service.createSubscription(any())).thenReturn(
                new ReportApi.ReportSubscription("s2", "t1", "name", "0 0 * * *", "daily",
                        List.of("a@b.c"), "pdf", true, "2026-01-01", null, null));
        mvc.perform(post("/api/dlp/reports/subscriptions")
                        .contentType("application/json")
                        .content("{\"templateId\":\"t1\",\"cron\":\"0 0 * * *\",\"format\":\"pdf\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("s2"));
        verify(service).createSubscription(any());
    }

    @Test
    void subscriptionsUpdateReturnsMap() throws Exception {
        when(service.updateSubscription(eq("s1"), any())).thenReturn(Map.of("id", "s1", "enabled", true));
        mvc.perform(put("/api/dlp/reports/subscriptions/s1")
                        .contentType("application/json")
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("s1"));
        verify(service).updateSubscription(eq("s1"), any());
    }

    @Test
    void subscriptionsDeleteReturnsMap() throws Exception {
        when(service.deleteSubscription("s1")).thenReturn(Map.of("deleted", "s1"));
        mvc.perform(delete("/api/dlp/reports/subscriptions/s1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value("s1"));
        verify(service).deleteSubscription("s1");
    }
}
