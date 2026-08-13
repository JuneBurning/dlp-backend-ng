package com.dlp.platform.audit.api;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.audit.service.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link AuditController} 单元测试（standalone MockMvc + Mockito）。
 * 覆盖 query / recording / export 三端点。
 */
class AuditControllerTest {

    private AuditService service;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        service = mock(AuditService.class);
        mvc = MockMvcBuilders.standaloneSetup(new AuditController(service)).build();
    }

    @Test
    void queryReturnsPage() throws Exception {
        when(service.query(any())).thenReturn(new Page<>(List.of(), 0, 1, 20, 0));

        mvc.perform(post("/api/audit/query")
                        .contentType("application/json")
                        .content("{\"channel\":\"network\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(0))
                .andExpect(jsonPath("$.data").isArray());
        verify(service).query(any());
    }

    @Test
    void recordingReturnsRef() throws Exception {
        when(service.getScreenRecording(eq("ev-1"))).thenReturn(new ScreenRecordingRef("obj-1", "ev-1"));

        mvc.perform(get("/api/audit/events/ev-1/recording"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectRef").value("obj-1"))
                .andExpect(jsonPath("$.eventId").value("ev-1"));
        verify(service).getScreenRecording("ev-1");
    }

    @Test
    void exportReturnsAck() throws Exception {
        when(service.export(any())).thenReturn(new ExportAck("job-1", 5, "pending", null));

        mvc.perform(post("/api/audit/export")
                        .contentType("application/json")
                        .content("{\"channel\":\"network\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value("job-1"))
                .andExpect(jsonPath("$.matchedCount").value(5))
                .andExpect(jsonPath("$.status").value("pending"))
                .andExpect(jsonPath("$.createdAt").exists()); // compact 构造器默认 Instant.now()
        verify(service).export(any());
    }
}
