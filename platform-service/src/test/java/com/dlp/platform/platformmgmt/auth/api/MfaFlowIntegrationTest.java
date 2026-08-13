package com.dlp.platform.platformmgmt.auth.api;

import com.dlp.platform.common.auth.TotpService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MFA（TOTP）+ LDAP 关闭态 集成测试。
 * 覆盖：enroll→bind→登录返回 mfaRequired+mfaToken→/mfa/verify 签发 token；
 *       错误码累计；恢复码；SMS（provider=log 响应回传 code）；LDAP 关闭返回 422。
 * 与 AuthFlowIntegrationTest 复用同一 H2 + schema.sql + DataInitializer（admin/admin123）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MfaFlowIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired TotpService totpService;

    @Test
    void totp_loginPending_thenVerify_issuesTokens() throws Exception {
        // 1) 管理员登录（admin 默认未启用 MFA）
        String adminToken = login("admin", "admin123");

        // 1b) /mfa/status：绑定前 enabled=false
        mockMvc.perform(get("/api/auth/mfa/status").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(false));

        // 2) enroll 取 secret
        MvcResult enroll = mockMvc.perform(get("/api/auth/mfa/qrcode")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.secret").isNotEmpty())
                .andExpect(jsonPath("$.data.qrCodeUri").value(org.hamcrest.Matchers.containsString("otpauth://totp/")))
                .andReturn();
        String secret = objectMapper.readTree(enroll.getResponse().getContentAsString()).at("/data/secret").asText();

        // 3) bind（用当前真实 TOTP 码）
        String code = totpService.currentCode(secret);
        MvcResult bind = mockMvc.perform(post("/api/auth/mfa/bind")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"secret\":\"" + secret + "\",\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recoveryCodes").isArray())
                .andReturn();
        JsonNode bindNode = objectMapper.readTree(bind.getResponse().getContentAsString());
        assertThat(bindNode.at("/data/recoveryCodes").size()).isGreaterThanOrEqualTo(8);

        // 3b) /mfa/status：绑定后 enabled=true
        mockMvc.perform(get("/api/auth/mfa/status").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.mfaType").value("totp"));

        // 4) 再次登录 → mfaRequired=true + mfaToken，无 accessToken
        MvcResult mfaLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mfaRequired").value(true))
                .andExpect(jsonPath("$.data.mfaToken").isNotEmpty())
                .andExpect(jsonPath("$.data.accessToken").doesNotExist())
                .andReturn();
        String mfaToken = objectMapper.readTree(mfaLogin.getResponse().getContentAsString()).at("/data/mfaToken").asText();

        // 5) /mfa/verify 错误码 → 401
        mockMvc.perform(post("/api/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + mfaToken + "\",\"code\":\"000000\"}"))
                .andExpect(status().isUnauthorized());

        // 6) /mfa/verify 正确码 → 签发 token
        String freshCode = totpService.currentCode(secret);
        MvcResult verify = mockMvc.perform(post("/api/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + mfaToken + "\",\"code\":\"" + freshCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();
        String verifiedToken = objectMapper.readTree(verify.getResponse().getContentAsString()).at("/data/accessToken").asText();

        // 7) 验证通过后可用 token 访问 /user/info
        mockMvc.perform(get("/api/user/info").header("Authorization", "Bearer " + verifiedToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("admin"));

        // 8) 已消费的 mfaToken 不能再用
        mockMvc.perform(post("/api/auth/mfa/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + mfaToken + "\",\"code\":\"" + totpService.currentCode(secret) + "\"}"))
                .andExpect(status().isUnauthorized());

        // 9) LDAP 关闭 → 422 + 业务规则错误
        mockMvc.perform(post("/api/auth/ldap/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isUnprocessableEntity());

        // 清理：关闭 MFA，恢复 admin 无 MFA 状态（避免污染共享上下文的其他测试）
        mockMvc.perform(post("/api/auth/mfa/disable").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        // 9b) /mfa/status：关闭后 enabled=false
        mockMvc.perform(get("/api/auth/mfa/status").header("Authorization", "Bearer " + adminToken))
                .andExpect(jsonPath("$.data.enabled").value(false));
    }

    @Test
    void sms_loginPending_thenSmsVerify_issuesTokens() throws Exception {
        String adminToken = login("admin", "admin123");
        // enroll + bind
        MvcResult enroll = mockMvc.perform(get("/api/auth/mfa/qrcode")
                        .header("Authorization", "Bearer " + adminToken))
                .andReturn();
        String secret = objectMapper.readTree(enroll.getResponse().getContentAsString()).at("/data/secret").asText();
        mockMvc.perform(post("/api/auth/mfa/bind")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"secret\":\"" + secret + "\",\"code\":\"" + totpService.currentCode(secret) + "\"}"))
                .andExpect(status().isOk());

        // 登录 → mfaRequired + mfaToken
        MvcResult mfaLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(jsonPath("$.data.mfaRequired").value(true))
                .andReturn();
        String mfaToken = objectMapper.readTree(mfaLogin.getResponse().getContentAsString()).at("/data/mfaToken").asText();

        // /mfa/sms/send → provider=log，响应回传 code（dev 联调用）
        MvcResult send = mockMvc.perform(post("/api/auth/mfa/sms/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + mfaToken + "\",\"phoneNumber\":\"13800138000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").isNotEmpty())
                .andReturn();
        String smsCode = objectMapper.readTree(send.getResponse().getContentAsString()).at("/data/code").asText();

        // /mfa/sms/verify → 签发 token
        mockMvc.perform(post("/api/auth/mfa/sms/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mfaToken\":\"" + mfaToken + "\",\"phoneNumber\":\"13800138000\",\"code\":\"" + smsCode + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty());

        // 清理
        mockMvc.perform(post("/api/auth/mfa/disable").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).at("/data/accessToken").asText();
    }
}
