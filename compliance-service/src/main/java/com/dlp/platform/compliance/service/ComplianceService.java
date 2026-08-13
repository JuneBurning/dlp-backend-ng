package com.dlp.platform.compliance.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.storage.ObjectStore;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.compliance.api.DashboardResponse;
import com.dlp.platform.compliance.api.ReportResponse;
import com.dlp.platform.compliance.repository.ComplianceMetricStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * 合规服务（Req 11.1–11.5）。
 */
@Service
public class ComplianceService {

    private static final Logger log = LoggerFactory.getLogger(ComplianceService.class);

    private final ComplianceMetricStore metricStore;
    private final ObjectStore objectStore;
    private final TenantGuard guard;

    public ComplianceService(ComplianceMetricStore metricStore, ObjectStore objectStore, TenantGuard guard) {
        this.metricStore = metricStore;
        this.objectStore = objectStore;
        this.guard = guard;
    }

    /** 合规仪表盘（Req 11.1/11.2）：聚合失败时不返回部分指标。 */
    public DashboardResponse getDashboard() {
        String tenantId = guard.currentTenantId();
        Map<String, Object> metrics;
        try {
            metrics = metricStore.aggregate(tenantId);
        } catch (Exception e) {
            log.error("合规聚合数据不可用 tenantId={}", tenantId, e);
            throw new BusinessRuleException(ErrorCode.STORAGE_UNAVAILABLE, "合规聚合数据不可用：" + e.getMessage());
        }
        return new DashboardResponse(tenantId, metrics, Instant.now().getEpochSecond());
    }

    /** 生成报表并导出到对象存储（Req 11.3/11.4/11.5）：失败时终止、不保留部分文件。 */
    public ReportResponse generateReport() {
        String tenantId = guard.currentTenantId();
        // 先聚合数据（生成阶段）；失败则终止，不落地任何文件
        Map<String, Object> metrics;
        try {
            metrics = metricStore.aggregate(tenantId);
        } catch (Exception e) {
            throw new BusinessRuleException(ErrorCode.STORAGE_UNAVAILABLE, "报表生成失败：聚合数据不可用：" + e.getMessage());
        }
        byte[] content = renderReport(tenantId, metrics);
        String objectRef;
        try {
            objectRef = objectStore.put(tenantId, "report-" + UUID.randomUUID(), content);
        } catch (Exception e) {
            // 导出失败：不保留部分文件（尚未写入则无；写入异常则对象存储语义保证原子性）
            log.error("报表导出失败 tenantId={}", tenantId, e);
            throw new BusinessRuleException(ErrorCode.STORAGE_UNAVAILABLE, "报表导出失败：" + e.getMessage());
        }
        return new ReportResponse(objectRef, content.length, Instant.now());
    }

    private byte[] renderReport(String tenantId, Map<String, Object> metrics) {
        return ("compliance-report:" + tenantId + ":" + metrics).getBytes(StandardCharsets.UTF_8);
    }
}
