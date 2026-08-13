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
 * SOAR 剧本库前端服务单元测试。
 * 全内存种子数据，无 mock 依赖。
 */
class SoarPlaybookServiceTest {

    private static final String TENANT = "t-soar";

    private SoarPlaybookService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        service = new SoarPlaybookService(new TenantGuard(new InMemorySecurityAuditAlerter()));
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
    void playbooks_noFilter_returnsAll() {
        Map<String, Object> r = service.playbooks(null, null);
        assertThat(items(r)).hasSize(4);
    }

    @Test
    void playbooks_filterByKeyword() {
        Map<String, Object> r = service.playbooks("USB", null);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("name")).asString().contains("USB");
    }

    @Test
    void playbooks_filterByEnabledTrue() {
        Map<String, Object> r = service.playbooks(null, true);
        assertThat(items(r)).hasSize(3);
        assertThat(items(r)).allSatisfy(p -> assertThat(p.get("enabled")).isEqualTo(true));
    }

    @Test
    void playbooks_filterByEnabledFalse() {
        Map<String, Object> r = service.playbooks(null, false);
        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("name")).asString().contains("USB");
    }

    @Test
    void playbooks_keywordAndEnabledCombo() {
        Map<String, Object> r = service.playbooks("响应", true);
        assertThat(items(r)).hasSize(3);
        assertThat(items(r)).allSatisfy(p -> assertThat(p.get("enabled")).isEqualTo(true));
    }

    @Test
    void playbooks_firstPlaybookHasNodesAndEdges() {
        Map<String, Object> r = service.playbooks(null, null);
        Map<String, Object> first = items(r).get(0);
        assertThat((List<?>) first.get("nodes")).hasSize(10);
        assertThat((List<?>) first.get("edges")).hasSize(5);
        assertThat(first.get("triggerCount")).isEqualTo(128);
    }

    @Test
    void playbooks_guardRequiresContext() {
        // 已在 @BeforeEach 设置上下文；调用不应抛租户上下文异常
        Map<String, Object> r = service.playbooks(null, null);
        assertThat(r).containsKey("items");
    }
}
