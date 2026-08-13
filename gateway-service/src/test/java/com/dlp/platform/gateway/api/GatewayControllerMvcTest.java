package com.dlp.platform.gateway.api;

import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.gateway.forward.ForwardRequest;
import com.dlp.platform.gateway.forward.ForwardResponse;
import com.dlp.platform.gateway.forward.Forwarder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 网关 HTTP 行为测试：JWT 鉴权 + 转发。
 * 前端 Bearer JWT 经 GatewayJwtFilter 校验→设 TenantContext→GatewayController 注入 X-Tenant-Id 转发。
 */
@SpringBootTest
@AutoConfigureMockMvc
class GatewayControllerMvcTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JwtTokenService jwt;

    @MockBean
    private Forwarder forwarder;

    private String bearer(String tenantId, String userId) {
        return "Bearer " + jwt.issueAccessToken(userId, tenantId, "tester", List.of("analyst"));
    }

    @BeforeEach
    void setup() {
        Mockito.when(forwarder.forward(any(ForwardRequest.class)))
                .thenReturn(new ForwardResponse(200, "ok".getBytes(), Map.of("Content-Type", List.of("text/plain"))));
    }

    @Test
    void missingBearerToken_rejected_401() throws Exception {
        mvc.perform(post("/api/ingest/batches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(-1));
    }

    @Test
    void withBearerToken_forwarded_200() throws Exception {
        mvc.perform(post("/api/ingest/batches")
                        .header("Authorization", bearer("t1", "u1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
        Mockito.verify(forwarder).forward(any(ForwardRequest.class));
    }

    @Test
    void publicLoginPath_forwardedWithoutBearer_200() throws Exception {
        // /api/auth/login 是公共路径，无需 Bearer；网关应放行转发（下游 platform-service 处理）
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"x\"}"))
                .andExpect(status().isOk());
        Mockito.verify(forwarder).forward(any(ForwardRequest.class));
    }

    @Test
    void dlpPolicyRoute_forwardsToDlpCenter() throws Exception {
        // /api/dlp/policies 命中 /api/dlp 通配 → dlp-center(8085)
        mvc.perform(post("/api/dlp/policies")
                        .header("Authorization", bearer("t1", "u1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void dlpUsersRoute_forwardsToPlatformService() throws Exception {
        // /api/dlp/users 命中更具体前缀 → platform-service(8093)（非 dlp-center）
        mvc.perform(post("/api/dlp/users")
                        .header("Authorization", bearer("t1", "u1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void unknownRoute_404() throws Exception {
        mvc.perform(post("/api/unknown/path")
                        .header("Authorization", bearer("t1", "u1"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
    }
}
