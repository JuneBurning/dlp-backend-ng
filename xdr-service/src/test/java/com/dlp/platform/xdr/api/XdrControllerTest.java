package com.dlp.platform.xdr.api;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.xdr.service.XdrService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link XdrController} 单元测试（standalone MockMvc + Mockito）。
 * 覆盖 /api/xdr/alerts/query 与 /api/xdr/alerts/correlate 两个端点的路由、委托、响应序列化。
 */
class XdrControllerTest {

    private XdrService service;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        service = mock(XdrService.class);
        mvc = MockMvcBuilders.standaloneSetup(new XdrController(service)).build();
    }

    @Test
    void queryReturnsPage() throws Exception {
        when(service.listAlerts(any())).thenReturn(new Page<>(List.of(), 0, 1, 20, 0));

        mvc.perform(post("/api/xdr/alerts/query")
                        .contentType("application/json")
                        .content("{\"domain\":\"network\",\"severity\":\"high\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(0))
                .andExpect(jsonPath("$.data").isArray());

        verify(service).listAlerts(any());
    }

    @Test
    void correlateReturnsIncidentDraft() throws Exception {
        when(service.correlate(any()))
                .thenReturn(new IncidentDraft("inc-1", List.of("a1", "a2"), "draft", null));

        mvc.perform(post("/api/xdr/alerts/correlate")
                        .contentType("application/json")
                        .content("{\"alertIds\":[\"a1\",\"a2\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidentId").value("inc-1"))
                .andExpect(jsonPath("$.status").value("draft"))
                .andExpect(jsonPath("$.alertIds[0]").value("a1"));

        verify(service).correlate(any());
    }
}
