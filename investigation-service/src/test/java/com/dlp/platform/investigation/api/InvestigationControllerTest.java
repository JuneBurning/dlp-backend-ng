package com.dlp.platform.investigation.api;

import com.dlp.platform.investigation.service.InvestigationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * {@link InvestigationController} 单元测试（standalone MockMvc + Mockito）。
 * 覆盖全部 7 个端点的路由 + 委托 + 响应序列化。
 */
class InvestigationControllerTest {

    private InvestigationService service;
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        service = mock(InvestigationService.class);
        mvc = MockMvcBuilders.standaloneSetup(new InvestigationController(service)).build();
    }

    @Test
    void searchReturnsResult() throws Exception {
        when(service.unifiedSearch(any())).thenReturn(new SearchResult(List.of(), 0));

        mvc.perform(post("/api/investigation/search")
                        .contentType("application/json")
                        .content("{\"query\":\"phishing\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.records").isArray());
        verify(service).unifiedSearch(any());
    }

    @Test
    void huntReturnsResult() throws Exception {
        when(service.huntByIOC(any()))
                .thenReturn(new HuntResult("IP", "1.2.3.4", 3, List.of(), List.of(), List.of()));

        mvc.perform(post("/api/investigation/hunt")
                        .contentType("application/json")
                        .content("{\"iocType\":\"IP\",\"value\":\"1.2.3.4\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("1.2.3.4"))
                .andExpect(jsonPath("$.matchedEvents").value(3));
        verify(service).huntByIOC(any());
    }

    @Test
    void expandIocReturnsExpansion() throws Exception {
        when(service.expandIoc(any()))
                .thenReturn(new IocExpansion("root", 2, List.of("root"), List.of(), false));

        mvc.perform(post("/api/investigation/ioc/expand")
                        .contentType("application/json")
                        .content("{\"iocType\":\"IP\",\"value\":\"1.2.3.4\",\"depth\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.root").value("root"))
                .andExpect(jsonPath("$.truncated").value(false));
        verify(service).expandIoc(any());
    }

    @Test
    void collectReturnsBundle() throws Exception {
        when(service.collectEvidence(any())).thenReturn(new EvidenceBundle("c1", List.of()));

        mvc.perform(post("/api/investigation/evidence/collect")
                        .contentType("application/json")
                        .content("{\"caseId\":\"c1\",\"refs\":[\"r1\",\"r2\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.caseId").value("c1"));
        verify(service).collectEvidence(any());
    }

    @Test
    void storeReturnsResponse() throws Exception {
        when(service.storeEvidence(any())).thenReturn(new StoreEvidenceResponse("e1", "obj-1", "hash-1"));

        mvc.perform(post("/api/investigation/evidence")
                        .contentType("application/json")
                        .content("{\"caseId\":\"c1\",\"content\":\"payload\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evidenceId").value("e1"))
                .andExpect(jsonPath("$.objectRef").value("obj-1"));
        verify(service).storeEvidence(any());
    }

    @Test
    void integrityReturnsResponse() throws Exception {
        when(service.verifyIntegrity(eq("e1"))).thenReturn(new IntegrityResponse("e1", true, "h", "h"));

        mvc.perform(get("/api/investigation/evidence/e1/integrity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.evidenceId").value("e1"))
                .andExpect(jsonPath("$.intact").value(true));
        verify(service).verifyIntegrity("e1");
    }

    @Test
    void deleteReturnsOkAndCallsService() throws Exception {
        doNothing().when(service).deleteEvidence("e1");

        mvc.perform(delete("/api/investigation/evidence/e1"))
                .andExpect(status().isOk());
        verify(service).deleteEvidence("e1");
    }
}
