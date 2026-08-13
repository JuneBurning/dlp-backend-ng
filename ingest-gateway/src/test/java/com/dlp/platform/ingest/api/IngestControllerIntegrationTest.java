package com.dlp.platform.ingest.api;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.ingest.domain.AgentToken;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Ingest 网关 HTTP 端到端测试：校验租户过滤器、统一异常处理与 @Valid 校验在真实 Spring 上下文下的行为。
 */
@SpringBootTest
@AutoConfigureMockMvc
class IngestControllerIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private static final String TENANT = "t1";

    @Test
    void register_happy_returnsToken() throws Exception {
        Map<String, Object> body = Map.of("agentId", "a1", "host", "h1", "platform", "linux", "version", "1.0.0");
        mvc.perform(post("/api/agents/register")
                        .header(ApiConstants.HEADER_TENANT_ID, TENANT)
                        .header(ApiConstants.HEADER_REQUEST_ID, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tenantId").value(TENANT));
    }

    @Test
    void register_missingTenantHeader_returns400TenantContextMissing() throws Exception {
        Map<String, Object> body = Map.of("agentId", "a1", "host", "h1", "platform", "linux", "version", "1.0.0");
        mvc.perform(post("/api/agents/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TENANT_CONTEXT_MISSING"));
    }

    @Test
    void register_missingRequiredField_returns400ValidationFailed() throws Exception {
        // 缺 host 字段
        Map<String, Object> body = Map.of("agentId", "a1", "platform", "linux", "version", "1.0.0");
        mvc.perform(post("/api/agents/register")
                        .header(ApiConstants.HEADER_TENANT_ID, TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void ingest_happy_returnsAck() throws Exception {
        // 先注册 agent 拿令牌
        Map<String, Object> reg = Map.of("agentId", "a2", "host", "h2", "platform", "linux", "version", "1.0.0");
        MvcResult regResult = mvc.perform(post("/api/agents/register")
                        .header(ApiConstants.HEADER_TENANT_ID, TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isOk()).andReturn();
        AgentToken token = objectMapper.readValue(regResult.getResponse().getContentAsString(), AgentToken.class);

        Map<String, Object> batch = Map.of("channel", "email",
                "events", List.of(Map.of("eventId", "e1", "host", "h2")));
        mvc.perform(post("/api/ingest/batches")
                        .header(ApiConstants.HEADER_TENANT_ID, TENANT)
                        .header(ApiConstants.HEADER_AGENT_TOKEN, token.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receivedCount").value(1))
                .andExpect(jsonPath("$.channel").value("email"))
                .andExpect(jsonPath("$.tenantId").value(TENANT));
    }

    @Test
    void ingest_invalidToken_returns401() throws Exception {
        Map<String, Object> batch = Map.of("channel", "email", "events", List.of(Map.of("eventId", "e1")));
        mvc.perform(post("/api/ingest/batches")
                        .header(ApiConstants.HEADER_TENANT_ID, TENANT)
                        .header(ApiConstants.HEADER_AGENT_TOKEN, "invalid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_FAILED"));
    }

    @Test
    void ingest_unknownChannel_returns400() throws Exception {
        Map<String, Object> reg = Map.of("agentId", "a3", "host", "h3", "platform", "linux", "version", "1.0.0");
        MvcResult regResult = mvc.perform(post("/api/agents/register")
                        .header(ApiConstants.HEADER_TENANT_ID, TENANT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(reg)))
                .andExpect(status().isOk()).andReturn();
        AgentToken token = objectMapper.readValue(regResult.getResponse().getContentAsString(), AgentToken.class);

        Map<String, Object> batch = Map.of("channel", "unknown", "events", List.of(Map.of("eventId", "e1")));
        mvc.perform(post("/api/ingest/batches")
                        .header(ApiConstants.HEADER_TENANT_ID, TENANT)
                        .header(ApiConstants.HEADER_AGENT_TOKEN, token.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
    }
}
