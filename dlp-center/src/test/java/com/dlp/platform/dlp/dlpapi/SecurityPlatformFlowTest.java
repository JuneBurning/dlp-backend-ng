package com.dlp.platform.dlp.dlpapi;

import com.dlp.platform.common.api.ApiConstants;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 安全产品与平台运维全链路冒烟测试（dlp-center 端）：杀毒/HIDS/NIDS/设置/平台运维/
 * RTR/MFA/实体主数据/零信任/SOAR 剧本。H2 + in-mem store 兜底。
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityPlatformFlowTest {

    @Autowired
    private MockMvc mvc;

    private static org.springframework.http.HttpHeaders headers() {
        org.springframework.http.HttpHeaders h = new org.springframework.http.HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.add(ApiConstants.HEADER_TENANT_ID, "t-default");
        return h;
    }

    private static final org.springframework.http.HttpHeaders HEADERS = headers();

    // ===== antivirus =====
    @Test
    void antivirus_bootstrap_and_actions() throws Exception {
        mvc.perform(get("/api/dlp/security/antivirus/bootstrap").headers(HEADERS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.stats.total").isNumber())
                .andExpect(jsonPath("$.data.endpoints").isArray())
                .andExpect(jsonPath("$.data.policies").isArray());

        mvc.perform(post("/api/dlp/security/antivirus/actions").headers(HEADERS)
                        .content("{\"action\":\"scan\",\"scanType\":\"quick\",\"ids\":[\"ep-1\"]}"))
                .andExpect(jsonPath("$.data.message").exists());

        mvc.perform(post("/api/dlp/security/antivirus/policies/publish").headers(HEADERS)
                        .content("{\"policy\":{\"id\":\"av-p1\",\"name\":\"标准防护策略\"}}"))
                .andExpect(jsonPath("$.data.policy.status").value("published"));
    }

    // ===== hids =====
    @Test
    void hids_bootstrap_detail_actions() throws Exception {
        mvc.perform(get("/api/dlp/hids/bootstrap").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.summary.protectedHosts").isNumber())
                .andExpect(jsonPath("$.data.detections").isArray());

        mvc.perform(get("/api/dlp/hids/detections/hd-1").headers(HEADERS))
                .andExpect(jsonPath("$.data.detection.id").value("hd-1"))
                .andExpect(jsonPath("$.data.timeline").isArray());

        mvc.perform(post("/api/dlp/hids/policies/clone").headers(HEADERS)
                        .content("{\"id\":\"hids-p1\",\"name\":\"克隆策略\"}"))
                .andExpect(jsonPath("$.data.policy.status").value("draft"));

        mvc.perform(post("/api/dlp/hids/actions").headers(HEADERS)
                        .content("{\"action\":\"isolate\",\"target\":\"rd-02.corp\"}"))
                .andExpect(jsonPath("$.data.message").exists());
    }

    // ===== nids =====
    @Test
    void nids_bootstrap_detail_actions() throws Exception {
        mvc.perform(get("/api/dlp/nids/bootstrap").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.overview.sensors").isNumber())
                .andExpect(jsonPath("$.data.alerts").isArray());

        mvc.perform(get("/api/dlp/nids/alerts/na-1").headers(HEADERS))
                .andExpect(jsonPath("$.data.alert.id").value("na-1"));

        mvc.perform(post("/api/dlp/nids/policies/save").headers(HEADERS)
                        .content("{\"policy\":{\"id\":\"nids-p1\",\"name\":\"标准网络检测策略\"}}"))
                .andExpect(jsonPath("$.data.policy.id").value("nids-p1"));
    }

    // ===== system-settings =====
    @Test
    void settings_smtp_ldap_siem_webhooks_retention_license_health() throws Exception {
        mvc.perform(get("/api/dlp/settings/smtp").headers(HEADERS)).andExpect(jsonPath("$.data.host").exists());
        mvc.perform(put("/api/dlp/settings/smtp").headers(HEADERS).content("{\"port\":587}"))
                .andExpect(jsonPath("$.data.success").value(true));
        mvc.perform(post("/api/dlp/settings/smtp/test").headers(HEADERS)).andExpect(jsonPath("$.data.success").value(true));

        mvc.perform(get("/api/dlp/settings/ldap").headers(HEADERS)).andExpect(jsonPath("$.data.serverUrl").exists());
        mvc.perform(post("/api/dlp/settings/ldap/sync").headers(HEADERS)).andExpect(jsonPath("$.data.success").value(true));

        mvc.perform(get("/api/dlp/settings/siem").headers(HEADERS)).andExpect(jsonPath("$.data.host").exists());

        mvc.perform(get("/api/dlp/settings/webhooks").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(post("/api/dlp/settings/webhooks").headers(HEADERS)
                        .content("{\"name\":\"测试钩子\",\"type\":\"soar\",\"url\":\"https://x\",\"events\":[\"a\"]}"))
                .andExpect(jsonPath("$.data.id").exists());
        mvc.perform(post("/api/dlp/settings/webhooks/wh-1/test").headers(HEADERS)).andExpect(jsonPath("$.data.success").value(true));
        mvc.perform(delete("/api/dlp/settings/webhooks/wh-3").headers(HEADERS)).andExpect(jsonPath("$.data.success").value(true));

        mvc.perform(get("/api/dlp/settings/retention").headers(HEADERS)).andExpect(jsonPath("$.data.policies").isArray());
        mvc.perform(get("/api/dlp/settings/license").headers(HEADERS)).andExpect(jsonPath("$.data.edition").exists());
        mvc.perform(get("/api/dlp/settings/health").headers(HEADERS)).andExpect(jsonPath("$.data.components").isArray());
    }

    // ===== platform ops =====
    @Test
    void platform_integrations_permissionBoundary_subscription() throws Exception {
        mvc.perform(get("/api/dlp/platform/integrations").headers(HEADERS)).andExpect(jsonPath("$.data.cards").isArray());
        mvc.perform(get("/api/dlp/platform/integrations/identity").headers(HEADERS)).andExpect(jsonPath("$.data.title").exists());
        mvc.perform(post("/api/dlp/platform/integrations").headers(HEADERS).content("{\"name\":\"新集成\",\"type\":\"siem\"}"))
                .andExpect(jsonPath("$.data.id").exists());
        mvc.perform(post("/api/dlp/platform/integrations/int-id-1/test").headers(HEADERS)).andExpect(jsonPath("$.data.success").value(true));
        mvc.perform(post("/api/dlp/platform/integrations/int-id-1/sync").headers(HEADERS)).andExpect(jsonPath("$.data.success").value(true));

        mvc.perform(get("/api/dlp/platform/permission-boundary").headers(HEADERS)).andExpect(jsonPath("$.data.metrics").isArray());
        mvc.perform(get("/api/dlp/platform/subscription").headers(HEADERS)).andExpect(jsonPath("$.data.current.planName").exists());
        mvc.perform(post("/api/dlp/platform/subscription/renew").headers(HEADERS).content("{\"planId\":\"enterprise\"}"))
                .andExpect(jsonPath("$.data.success").value(true));
        mvc.perform(put("/api/dlp/platform/subscription/auto-renew").headers(HEADERS).content("{\"enabled\":false}"))
                .andExpect(jsonPath("$.data.autoRenew").value(false));
    }

    // ===== rtr-center =====
    @Test
    void rtr_bootstrap_detail_action_batch() throws Exception {
        mvc.perform(get("/api/dlp/rtr-center/bootstrap").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.summary.total").isNumber())
                .andExpect(jsonPath("$.data.sessions").isArray());
        mvc.perform(get("/api/dlp/rtr-center/sessions/rtr-1").headers(HEADERS)).andExpect(jsonPath("$.data.commandHistory").isArray());
        mvc.perform(post("/api/dlp/rtr-center/sessions/rtr-1/action").headers(HEADERS)
                        .content("{\"action\":\"run-command\",\"command\":\"whoami\"}"))
                .andExpect(jsonPath("$.data.success").value(true));
        mvc.perform(post("/api/dlp/rtr-center/batch").headers(HEADERS)
                        .content("{\"action\":\"contain-host\",\"ids\":[\"rtr-1\"]}"))
                .andExpect(jsonPath("$.data.count").value(1));
    }

    // ===== mfa =====
    @Test
    void mfa_users_policies_ipwhitelist() throws Exception {
        mvc.perform(get("/api/dlp/mfa/users").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray())
                .andExpect(jsonPath("$.data.stats.totpCount").isNumber());
        mvc.perform(post("/api/dlp/mfa/users/u-4/reset").headers(HEADERS)).andExpect(jsonPath("$.data.userId").value("u-4"));
        mvc.perform(get("/api/dlp/mfa/policies").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(put("/api/dlp/mfa/policies/r-auditor").headers(HEADERS)
                        .content("{\"enforceMfa\":true,\"mfaTypes\":[\"totp\"]}"))
                .andExpect(jsonPath("$.data.policy.enforceMfa").value(true));
        mvc.perform(get("/api/dlp/mfa/ip-whitelist").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(post("/api/dlp/mfa/ip-whitelist").headers(HEADERS)
                        .content("{\"cidr\":\"10.1.0.0/16\",\"description\":\"新段\"}"))
                .andExpect(jsonPath("$.data.id").exists());
        mvc.perform(delete("/api/dlp/mfa/ip-whitelist/ipw-2").headers(HEADERS)).andExpect(jsonPath("$.data.deleted").value(true));
    }

    // ===== entity-master =====
    @Test
    void entityMaster_stats_identities_devices_accounts_links() throws Exception {
        mvc.perform(get("/api/dlp/entity-master/stats").headers(HEADERS)).andExpect(jsonPath("$.data.identityCount").isNumber());
        mvc.perform(get("/api/dlp/entity-master/identities").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/entity-master/devices").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/entity-master/accounts").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/entity-master/links").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(post("/api/dlp/entity-master/links/ln-3/confirm").headers(HEADERS))
                .andExpect(jsonPath("$.data.confirmed").value(true));
    }

    // ===== zero-trust =====
    @Test
    void zeroTrust_identity_nac_segmentation_appaccess_continuous() throws Exception {
        mvc.perform(get("/api/dlp/zero-trust/identity/credential-health").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/identity/conditional-access").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(post("/api/dlp/zero-trust/identity/conditional-access").headers(HEADERS)
                        .content("{\"name\":\"新规则\",\"action\":\"deny\"}")).andExpect(jsonPath("$.data.id").exists());
        mvc.perform(get("/api/dlp/zero-trust/identity/session-assessment").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/identity/adaptive-downgrade").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/identity/pam").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/identity/byod-management").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/identity/device-certificates").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());

        mvc.perform(get("/api/dlp/zero-trust/nac/terminals").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/nac/overview").headers(HEADERS)).andExpect(jsonPath("$.data.kpis").exists());
        mvc.perform(get("/api/dlp/zero-trust/nac/terminals/nac-1").headers(HEADERS)).andExpect(jsonPath("$.data.complianceChecks").isArray());
        mvc.perform(get("/api/dlp/zero-trust/nac/admission-policies").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());

        mvc.perform(get("/api/dlp/zero-trust/segmentation/policies").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(post("/api/dlp/zero-trust/segmentation/policies").headers(HEADERS)
                        .content("{\"sourceSegment\":\"dmz\",\"destinationSegment\":\"db\",\"allowedServices\":[\"https\"],\"enforcementStatus\":\"enforced\"}"))
                .andExpect(jsonPath("$.data.id").exists());
        mvc.perform(get("/api/dlp/zero-trust/segmentation/flows").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/segmentation/flows/fl-1").headers(HEADERS)).andExpect(jsonPath("$.data.verdict").exists());
        mvc.perform(get("/api/dlp/zero-trust/segmentation/firewall-rules").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/segmentation/overview").headers(HEADERS)).andExpect(jsonPath("$.data.kpis").exists());
        mvc.perform(get("/api/dlp/zero-trust/segmentation/dependency-graph").headers(HEADERS)).andExpect(jsonPath("$.data.nodes").isArray());

        mvc.perform(get("/api/dlp/zero-trust/app-access/discovered-apps").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/app-access/authorization-decisions").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/app-access/gateway-routes").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());

        mvc.perform(get("/api/dlp/zero-trust/continuous/adjustment-sessions").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/continuous/downgrade-events").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(get("/api/dlp/zero-trust/continuous/downgrade-events/de-1").headers(HEADERS)).andExpect(jsonPath("$.data.timeline").isArray());
    }

    // ===== soar playbooks =====
    @Test
    void soar_playbooks_list() throws Exception {
        mvc.perform(get("/api/dlp/soar/playbooks").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.items").isArray())
                .andExpect(jsonPath("$.data.items[0].nodes").isArray());
    }

    // ===== behavior-rules =====
    @Test
    void behaviorRules_list_create_update_toggle_delete() throws Exception {
        mvc.perform(get("/api/dlp/behavior-rules").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total", org.hamcrest.Matchers.greaterThanOrEqualTo(4)))
                .andExpect(jsonPath("$.data.items[0].designerConfig").exists())
                .andExpect(jsonPath("$.data.stats.total").exists());

        mvc.perform(get("/api/dlp/behavior-rules?channel=network").headers(HEADERS))
                .andExpect(jsonPath("$.data.items[0].channel").value("network"));

        String id = com.jayway.jsonpath.JsonPath.parse(
                mvc.perform(post("/api/dlp/behavior-rules").headers(HEADERS)
                        .content("{\"name\":\"测试行为规则\",\"channel\":\"file\",\"severity\":\"high\","
                                + "\"action\":\"block\",\"mode\":\"enforce\",\"priority\":\"p2\","
                                + "\"enabled\":true,\"publishStatus\":\"draft\",\"scope\":{},\"dataCondition\":{},"
                                + "\"channelControls\":{},\"responseConfig\":{},\"approvalConfig\":{},"
                                + "\"designerConfig\":{},\"indicators\":[],\"controls\":[],\"destinations\":[],"
                                + "\"exceptions\":[],\"linkedProfileIds\":[],\"impactPreview\":{},"
                                + "\"validationCases\":[],\"exceptionRequests\":[]}"))
                .andExpect(jsonPath("$.data.id").exists())
                .andReturn().getResponse().getContentAsString()
        ).read("$.data.id");

        mvc.perform(put("/api/dlp/behavior-rules/" + id).headers(HEADERS)
                        .content("{\"name\":\"测试行为规则-改\",\"severity\":\"critical\"}"))
                .andExpect(jsonPath("$.data.success").value(true));

        mvc.perform(put("/api/dlp/behavior-rules/" + id + "/toggle").headers(HEADERS)
                        .content("{\"enabled\":false}"))
                .andExpect(jsonPath("$.data.enabled").value(false));

        mvc.perform(delete("/api/dlp/behavior-rules/" + id).headers(HEADERS))
                .andExpect(jsonPath("$.data.success").value(true));
    }

    // ===== user-profiles =====
    @Test
    void userProfiles_list_filtered() throws Exception {
        mvc.perform(get("/api/dlp/user-profiles").headers(HEADERS))
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.items").isArray())
                .andExpect(jsonPath("$.data.stats.critical").isNumber());
        mvc.perform(get("/api/dlp/user-profiles?riskLevel=critical").headers(HEADERS))
                .andExpect(jsonPath("$.data.items[0].riskLevel").value("critical"));
        mvc.perform(get("/api/dlp/user-profiles?watchlisted=true").headers(HEADERS))
                .andExpect(jsonPath("$.data.items[0].watchlisted").value(true));
    }

    // ===== departments CRUD (extended) =====
    @Test
    void departments_crud_users_import() throws Exception {
        mvc.perform(get("/api/dlp/org/departments").headers(HEADERS)).andExpect(jsonPath("$.code").value(0));
        String id = com.jayway.jsonpath.JsonPath.parse(
                mvc.perform(post("/api/dlp/org/departments").headers(HEADERS)
                                .content("{\"name\":\"测试部门\"}"))
                        .andExpect(jsonPath("$.data.id").exists())
                        .andReturn().getResponse().getContentAsString()
        ).read("$.data.id");
        mvc.perform(put("/api/dlp/org/departments/" + id).headers(HEADERS).content("{\"name\":\"测试部门-改\"}"))
                .andExpect(jsonPath("$.data.name").value("测试部门-改"));
        mvc.perform(get("/api/dlp/org/departments/dept-财务部/users").headers(HEADERS)).andExpect(jsonPath("$.data.items").isArray());
        mvc.perform(post("/api/dlp/org/departments/dept-财务部/import").headers(HEADERS)).andExpect(jsonPath("$.data.imported").isNumber());
        mvc.perform(delete("/api/dlp/org/departments/" + id).headers(HEADERS)).andExpect(jsonPath("$.data.deleted").value(true));
    }
}
