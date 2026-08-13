package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * 受监控用户风险画像服务单元测试。
 * 画像主体为种子；alertCount 从 AlertService.allForTenant 按用户聚合派生。
 */
@ExtendWith(MockitoExtension.class)
class UserProfileServiceTest {

    private static final String TENANT = "t-profile";

    @Mock
    private AlertService alertService;

    private TenantGuard guard;
    private UserProfileService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new UserProfileService(alertService, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AlertEntity alert(String user) {
        AlertEntity e = new AlertEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(TENANT);
        e.setUserAccount(user);
        e.setTime(Instant.now());
        return e;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> items(Map<String, Object> r) {
        return (List<Map<String, Object>>) r.get("items");
    }

    @Test
    void list_noAlerts_returnsAllSortedByRiskDesc() {
        when(alertService.allForTenant()).thenReturn(List.of());

        Map<String, Object> r = service.list(null, null, null, null, null);

        assertThat(items(r)).hasSize(6);
        assertThat(items(r).get(0).get("username")).isEqualTo("zhouqi");  // 95 最高
    }

    @Test
    void list_filterByRiskLevelCritical() {
        when(alertService.allForTenant()).thenReturn(List.of());

        Map<String, Object> r = service.list(null, null, "critical", null, null);

        assertThat(items(r)).hasSize(2);
        assertThat(items(r)).allSatisfy(p -> assertThat(p.get("riskLevel")).isEqualTo("critical"));
    }

    @Test
    void list_filterByWatchlistedTrue() {
        when(alertService.allForTenant()).thenReturn(List.of());

        Map<String, Object> r = service.list(null, null, null, true, null);

        assertThat(items(r)).hasSize(4);
        assertThat(items(r)).allSatisfy(p -> assertThat(p.get("watchlisted")).isEqualTo(true));
    }

    @Test
    void list_filterByKeyword() {
        when(alertService.allForTenant()).thenReturn(List.of());

        Map<String, Object> r = service.list(null, null, null, null, "张");

        assertThat(items(r)).hasSize(1);
        assertThat(items(r).get(0).get("fullName")).isEqualTo("张三");
    }

    @Test
    void list_alertCountAggregatedFromAlerts() {
        when(alertService.allForTenant()).thenReturn(List.of(
                alert("zhangsan"), alert("zhangsan")));

        Map<String, Object> r = service.list(null, null, null, null, "张");

        Map<String, Object> zhangsan = items(r).get(0);
        assertThat(zhangsan.get("alertCount")).isEqualTo(2L);
        assertThat(zhangsan.get("anomalyCount")).isEqualTo(4L);   // alertCount * 2
    }

    @Test
    void list_pagination() {
        when(alertService.allForTenant()).thenReturn(List.of());

        Map<String, Object> r = service.list(1, 2, null, null, null);

        assertThat(items(r)).hasSize(2);
        assertThat(r.get("total")).isEqualTo(6L);
    }

    @Test
    void list_statsCountsCriticalAndHigh() {
        when(alertService.allForTenant()).thenReturn(List.of());

        Map<String, Object> r = service.list(null, null, null, null, null);
        Map<String, Long> stats = (Map<String, Long>) r.get("stats");

        assertThat(stats.get("critical")).isEqualTo(2L);
        assertThat(stats.get("high")).isEqualTo(2L);
        assertThat(stats.get("watchlisted")).isEqualTo(4L);
    }
}
