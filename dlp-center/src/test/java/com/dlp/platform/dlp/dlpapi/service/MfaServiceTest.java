package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * MFA 管理前端服务单元测试。
 * 全内存种子数据，无 mock 依赖。
 */
class MfaServiceTest {

    private static final String TENANT = "t-mfa";

    private MfaService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        service = new MfaService(new TenantGuard(new InMemorySecurityAuditAlerter()));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items(Map<String, Object> r) {
        return (List<Map<String, Object>>) r.get("items");
    }

    @Test
    void users_noFilter_returnsAll() {
        Map<String, Object> r = service.users(null, null, null, null, null);
        assertThat(items(r)).hasSize(5);
        assertThat(r.get("total")).isEqualTo(5L);
    }

    @Test
    void users_filterByKeyword() {
        Map<String, Object> r = service.users("zhang", null, null, null, null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("username")).isEqualTo("zhangsan");
    }

    @Test
    void users_filterByMfaType() {
        Map<String, Object> r = service.users(null, "totp", null, null, null);
        assertThat(items(r)).hasSize(3);
    }

    @Test
    void users_filterByRoleId() {
        Map<String, Object> r = service.users(null, null, "r-admin", null, null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("roleId")).isEqualTo("r-admin");
    }

    @Test
    void users_statsCountsMfaTypes() {
        Map<String, Object> r = service.users(null, null, null, null, null);
        Map<String, Long> stats = (Map<String, Long>) r.get("stats");
        assertThat(stats.get("totpCount")).isEqualTo(3L);
        assertThat(stats.get("smsCount")).isEqualTo(1L);
        assertThat(stats.get("noneCount")).isEqualTo(1L);
        assertThat(stats.get("enforcedRoleCount")).isEqualTo(3L);
    }

    @Test
    void reset_existingUser_clearsMfa() {
        Map<String, Object> r = service.reset("u-2");
        assertThat(r.get("userId")).isEqualTo("u-2");
        assertThat(r.get("username")).isEqualTo("zhangsan");
        assertThat(r.get("message")).asString().contains("已重置");

        Map<String, Object> users = service.users(null, "none", null, null, null);
        assertThat(items(users)).anySatisfy(u -> assertThat(u.get("id")).isEqualTo("u-2"));
    }

    @Test
    void reset_notFound_returnsNotFoundMessage() {
        Map<String, Object> r = service.reset("missing");
        assertThat(r.get("userId")).isEqualTo("missing");
        assertThat(r.get("username")).isEqualTo("");
        assertThat(r.get("message")).asString().contains("用户不存在");
    }

    @Test
    void policies_returnsAll() {
        Map<String, Object> r = service.policies();
        assertThat(items(r)).hasSize(5);
        assertThat(r.get("total")).isEqualTo(5);
    }

    @Test
    void updatePolicy_existingRole_updatesFields() {
        Map<String, Object> r = service.updatePolicy("r-auditor",
                Map.of("enforceMfa", true, "mfaTypes", List.of("totp")));

        Map<String, Object> pol = (Map<String, Object>) r.get("policy");
        assertThat(pol.get("enforceMfa")).isEqualTo(true);
        assertThat(pol.get("mfaTypes")).isEqualTo(List.of("totp"));
        assertThat(r.get("affectedUserCount")).isEqualTo(1L);
    }

    @Test
    void updatePolicy_newRole_createsPolicy() {
        Map<String, Object> r = service.updatePolicy("r-new",
                Map.of("enforceMfa", true));

        Map<String, Object> pol = (Map<String, Object>) r.get("policy");
        assertThat(pol.get("roleId")).isEqualTo("r-new");
        assertThat(pol.get("enforceMfa")).isEqualTo(true);
        assertThat(r.get("affectedUserCount")).isEqualTo(0L);
    }

    @Test
    void listIpWhitelist_paged() {
        Map<String, Object> r = service.listIpWhitelist(1, 1);
        assertThat(items(r)).hasSize(1);
        assertThat(r.get("total")).isEqualTo(2L);
    }

    @Test
    void addIpWhitelist_returnsEntryWithId() {
        Map<String, Object> r = service.addIpWhitelist(Map.of("cidr", "1.2.3.0/24", "description", "测试"));

        assertThat(r.get("cidr")).isEqualTo("1.2.3.0/24");
        assertThat((String) r.get("id")).startsWith("ipw-");

        Map<String, Object> all = service.listIpWhitelist(null, null);
        assertThat(items(all)).hasSize(3);
    }

    @Test
    void deleteIpWhitelist_existing_returnsDeletedTrue() {
        Map<String, Object> r = service.deleteIpWhitelist("ipw-1");
        assertThat(r.get("id")).isEqualTo("ipw-1");
        assertThat(r.get("cidr")).isEqualTo("10.0.0.0/8");
        assertThat(r.get("deleted")).isEqualTo(true);
    }

    @Test
    void deleteIpWhitelist_notFound_returnsDeletedFalse() {
        Map<String, Object> r = service.deleteIpWhitelist("missing");
        assertThat(r.get("deleted")).isEqualTo(false);
        assertThat(r.get("cidr")).isEqualTo("");
    }
}
