package com.dlp.platform.etl.api;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.etl.handler.EtlHandler;
import com.dlp.platform.etl.repository.EtlRunStore;
import com.dlp.platform.etl.repository.SourceConfigStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link EtlController} 单元测试（standalone MockMvc + Mockito，无 Spring 上下文）。
 * 覆盖 5 个端点：ingest / sources(GET,POST) / runs / stats。
 */
class EtlControllerTest {

    private EtlHandler handler;
    private SourceConfigStore sourceStore;
    private EtlRunStore runStore;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        handler = mock(EtlHandler.class);
        sourceStore = mock(SourceConfigStore.class);
        runStore = mock(EtlRunStore.class);
        mvc = MockMvcBuilders.standaloneSetup(new EtlController(handler, sourceStore, runStore)).build();
    }

    @Test
    void ingestReturnsOkAndCallsHandler() throws Exception {
        doNothing().when(handler).ingest(any(), any(), eq("tenant-a"));
        when(handler.stats()).thenReturn(Map.of("total", 0));

        mvc.perform(post("/api/dlp/etl/ingest")
                        .header(ApiConstants.HEADER_TENANT_ID, "tenant-a")
                        .param("sourceType", "SIEM")
                        .contentType("application/json")
                        .content("{\"eventId\":\"e1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.accepted").value(true));

        verify(handler).ingest(eq("{\"eventId\":\"e1\"}"), eq("SIEM"), eq("tenant-a"));
    }

    @Test
    void sourcesGetReturnsList() throws Exception {
        SourceConfigStore.SourceConfig cfg = new SourceConfigStore.SourceConfig(
                "t1", "FILE", true, 30000L, Map.of("path", "/x"));
        when(sourceStore.forTenant("t1")).thenReturn(List.of(cfg));

        mvc.perform(get("/api/dlp/etl/sources").header(ApiConstants.HEADER_TENANT_ID, "t1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].sourceType").value("FILE"));
    }

    @Test
    void sourcesPostRegistersConfig() throws Exception {
        SourceConfigStore.SourceConfig cfg = new SourceConfigStore.SourceConfig(
                "t1", "SYSLOG", true, null, Map.of());
        when(sourceStore.forTenant("t1")).thenReturn(List.of(cfg));

        mvc.perform(post("/api/dlp/etl/sources")
                        .header(ApiConstants.HEADER_TENANT_ID, "t1")
                        .contentType("application/json")
                        .content("{\"sourceType\":\"SYSLOG\",\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.sourceType").value("SYSLOG"));

        verify(sourceStore).register(any(SourceConfigStore.SourceConfig.class));
    }

    @Test
    void runsReturnsPaginated() throws Exception {
        when(runStore.forTenant(eq("t1"), any(), any()))
                .thenReturn(Map.of("items", List.of(), "total", 0, "page", 1, "pageSize", 20));

        mvc.perform(get("/api/dlp/etl/runs")
                        .header(ApiConstants.HEADER_TENANT_ID, "t1")
                        .param("page", "1").param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void statsReturnsSnapshot() throws Exception {
        when(handler.stats()).thenReturn(Map.of("total", 5, "ok", 4, "fail", 1));
        when(runStore.stats()).thenReturn(Map.of("total", 5L));

        mvc.perform(get("/api/dlp/etl/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handler.total").value(5))
                .andExpect(jsonPath("$.data.runs.total").value(5));
    }
}
