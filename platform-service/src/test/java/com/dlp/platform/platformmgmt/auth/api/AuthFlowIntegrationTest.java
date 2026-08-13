package com.dlp.platform.platformmgmt.auth.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 端到端登录链路集成测试（@SpringBootTest 启动完整上下文：
 * H2 + schema.sql + data.sql + AuthTenantContextFilter + RequirePermissionInterceptor + DataInitializer）。
 *
 * <p>覆盖标准 RBAC：admin(super_admin→通配 "*") 调通 /api/dlp/**；
 * analyst 用户无 users:view 权限 → 403；无注解端点(/api/user/info)放行。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AuthFlowIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    @Order(1)
    void login_thenAccessAllProtectedEndpoints() throws Exception {
        String token = login("admin", "admin123").accessToken();

        mockMvc.perform(get("/api/user/info").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.userId").value("u-admin"))
                .andExpect(jsonPath("$.data.username").value("admin"))
                .andExpect(jsonPath("$.data.roles", hasItem("super_admin")));

        // super_admin 持有通配 "*"，/api/auth/codes 返回 ["*"]
        mockMvc.perform(get("/api/auth/codes").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data", hasItem("*")));

        mockMvc.perform(get("/api/menu/all").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("Dashboard"));

        mockMvc.perform(get("/api/dlp/platform/tenants").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].name").value("默认租户"))
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(get("/api/dlp/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].username").value("admin"))
                .andExpect(jsonPath("$.data.items[0].roles", hasItem("super_admin")))
                .andExpect(jsonPath("$.data.stats.total").value(1));

        mockMvc.perform(get("/api/dlp/roles").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(5))
                .andExpect(jsonPath("$.data.items[0].permissions").isArray());

        mockMvc.perform(get("/api/dlp/audit-logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total", greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/dlp/audit-logs/stats").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCount", greaterThanOrEqualTo(1)));
    }

    @Test
    @Order(2)
    void wrongPassword_returnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(3)
    void protectedEndpointWithoutToken_returnsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/user/info"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(4)
    void refresh_rotatesAndOldTokenRevoked() throws Exception {
        TokenPair tokens = login("admin", "admin123");
        MvcResult refreshResult = mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + tokens.refreshToken() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
        JsonNode refreshNode = objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        String newRefresh = refreshNode.at("/data/refreshToken").asText();
        assertThat(newRefresh).isNotEqualTo(tokens.refreshToken());

        // 旧 refresh token 已吊销，再次刷新应 401
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + tokens.refreshToken() + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(5)
    void createUser_thenLoginAsNewUser() throws Exception {
        String adminToken = login("admin", "admin123").accessToken();
        String body = "{\"username\":\"analyst1\",\"fullName\":\"安分析师\",\"email\":\"a@dlp.local\","
                + "\"phone\":\"13800000000\",\"roles\":[\"analyst\"],\"department\":\"SOC\",\"password\":\"Analyst@2026\"}";
        mockMvc.perform(post("/api/dlp/users").header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("analyst1"))
                .andExpect(jsonPath("$.data.roles", hasItem("analyst")));

        // 新用户可登录
        login("analyst1", "Analyst@2026");
    }

    @Test
    @Order(6)
    void analyst_withoutPermission_gets403_butUnannotatedEndpointOk() throws Exception {
        // analyst1 在 Order(5) 已创建，角色 analyst（无 users:view）
        String token = login("analyst1", "Analyst@2026").accessToken();

        // 受 /api/dlp/** 拦截且无权限 → 403 信封 {code:-1}
        mockMvc.perform(get("/api/dlp/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(-1));

        // super_admin 通配全量放行
        String adminToken = login("admin", "admin123").accessToken();
        mockMvc.perform(get("/api/dlp/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // 无注解端点放行（已登录即可）
        mockMvc.perform(get("/api/user/info").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    private TokenPair login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return new TokenPair(node.at("/data/accessToken").asText(), node.at("/data/refreshToken").asText());
    }

    private record TokenPair(String accessToken, String refreshToken) {
    }
}
