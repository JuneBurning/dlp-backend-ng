package com.dlp.platform.compliance.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.compliance.api.DashboardResponse;
import com.dlp.platform.compliance.api.ReportResponse;
import com.dlp.platform.compliance.repository.ComplianceMetricStore;
import com.dlp.platform.compliance.repository.InMemoryComplianceMetricStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 合规服务单元测试（Req 11.1–11.5 的分支与错误）。
 */
class ComplianceServiceTest {

    private static final String TENANT = "t1";

    private InMemoryComplianceMetricStore metricStore;
    private InMemoryObjectStore objectStore;
    private ComplianceService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        metricStore = new InMemoryComplianceMetricStore();
        objectStore = new InMemoryObjectStore();
        service = new ComplianceService(metricStore, objectStore, new TenantGuard(new InMemorySecurityAuditAlerter()));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @Test
    void dashboard_happy_returnsMetrics() {
        metricStore.putMetrics(TENANT, Map.of("compliantRate", 0.95));
        DashboardResponse resp = service.getDashboard();
        assertThat(resp.metrics()).containsEntry("compliantRate", 0.95);
    }

    @Test
    void dashboard_aggregationFails_returnsErrorNoPartial() {
        metricStore.setFailing(true);
        assertThatThrownBy(() -> service.getDashboard())
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.STORAGE_UNAVAILABLE);
    }

    @Test
    void report_happy_exportsToObjectStore() {
        metricStore.putMetrics(TENANT, Map.of("compliantRate", 0.95));
        ReportResponse resp = service.generateReport();
        assertThat(resp.objectRef()).isNotBlank();
        assertThat(objectStore.exists(resp.objectRef())).isTrue();
    }

    @Test
    void report_generationFails_noFileExported() {
        metricStore.setFailing(true);
        assertThatThrownBy(() -> service.generateReport())
                .isInstanceOf(BusinessRuleException.class);
        // 无部分文件被导出
        assertThat(objectStore.count()).isZero();
    }
}
