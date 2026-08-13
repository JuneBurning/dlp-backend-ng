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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * NidsService 单元测试（纯种子数据前端服务，仅依赖 TenantGuard）。
 * 覆盖 bootstrap、detail（命中/未命中）、savePolicy/publishPolicy/clonePolicy、action 分支。
 */
class NidsServiceTest {

    private static final String TENANT = "t1";

    private TenantGuard guard;
    private NidsService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req-1"));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new NidsService(guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @Test
    void bootstrap_returnsOverviewAndSeedData() {
        Map<String, Object> r = service.bootstrap();
        @SuppressWarnings("unchecked")
        Map<String, Object> overview = (Map<String, Object>) r.get("overview");
        assertThat(overview.get("sensors")).isEqualTo(4);
        assertThat(overview.get("throughput")).isEqualTo("1.2 Gbps");
        assertThat((List<?>) r.get("sensors")).hasSize(4);
        assertThat((List<?>) r.get("alerts")).hasSize(4);
        assertThat((List<?>) r.get("sessions")).isNotEmpty();
        assertThat((List<?>) r.get("rulePacks")).isNotEmpty();
        assertThat(r.get("ruleSets")).isNotNull();
        assertThat(r.get("policyPack")).isNotNull();
    }

    @Test
    void detail_matchingId_returnsAlert() {
        Map<String, Object> r = service.detail("na-2");
        @SuppressWarnings("unchecked")
        Map<String, Object> alert = (Map<String, Object>) r.get("alert");
        assertThat(alert.get("id")).isEqualTo("na-2");
        assertThat(alert.get("title")).asString().contains("暴力破解");
    }

    @Test
    void detail_unknownId_returnsFirstAlert() {
        Map<String, Object> r = service.detail("nope");
        @SuppressWarnings("unchecked")
        Map<String, Object> alert = (Map<String, Object>) r.get("alert");
        assertThat(alert.get("id")).isEqualTo("na-1");
    }

    @Test
    void detail_includesTrafficProfileAndTimeline() {
        Map<String, Object> r = service.detail("na-1");
        assertThat(r.get("trafficProfile")).isNotNull();
        assertThat(r.get("timeline")).isNotNull();
        assertThat(r.get("evidenceBlocks")).isNotNull();
    }

    @Test
    void savePolicy_null_returnsEmptyPolicy() {
        Map<String, Object> r = service.savePolicy(null);
        assertThat(r.get("policy")).isEqualTo(Map.of());
    }

    @Test
    void savePolicy_echoesPolicy() {
        Map<String, Object> r = service.savePolicy(Map.of("name", "p"));
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("name")).isEqualTo("p");
    }

    @Test
    void publishPolicy_bumpsVersion() {
        Map<String, Object> r = service.publishPolicy(Map.of("version", "3.0"));
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("version")).isEqualTo("3.1");
        assertThat(p.get("status")).isEqualTo("published");
    }

    @Test
    void publishPolicy_null_defaultsVersion() {
        Map<String, Object> r = service.publishPolicy(null);
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("version")).isEqualTo("1.1");
    }

    @Test
    void clonePolicy_setsDraftStatusAndName() {
        Map<String, Object> r = service.clonePolicy("p1", "my-clone");
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("id")).asString().contains("p1");
        assertThat(p.get("status")).isEqualTo("draft");
        assertThat(p.get("name")).isEqualTo("my-clone");
    }

    @Test
    void clonePolicy_nullName_defaultsToClone() {
        Map<String, Object> r = service.clonePolicy("p2", null);
        @SuppressWarnings("unchecked")
        Map<String, Object> p = (Map<String, Object>) r.get("policy");
        assertThat(p.get("name")).isEqualTo("克隆策略");
    }

    @Test
    void action_block_returnsMessageWithTarget() {
        Map<String, Object> r = service.action("block", "1.2.3.4", null);
        assertThat(r.get("message")).asString().contains("1.2.3.4");
    }

    @Test
    void action_pcap_aliasWorks() {
        Map<String, Object> r = service.action("pcap", "host-1", null);
        assertThat(r.get("message")).asString().contains("host-1");
    }

    @Test
    void action_replay_usesType() {
        Map<String, Object> r = service.action("replay", null, "case-1");
        assertThat(r.get("message")).asString().contains("case-1");
    }

    @Test
    void action_unknown_returnsGeneric() {
        Map<String, Object> r = service.action("custom", null, null);
        assertThat(r.get("message")).asString().contains("custom");
    }
}
