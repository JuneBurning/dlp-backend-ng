package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.ComplianceReportService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * DLP 合规报表控制器（对接 apps/web-antd/src/api/dlp/{compliance,external-submission}.ts，9+1 端点）。
 * SLA 聚合 = TimeSeriesStore（ClickHouse）；报表导出 = ObjectStore（MinIO）；订阅 = JPA（PostgreSQL）。
 */
@RestController
@RequestMapping("/api/dlp/reports")
public class ComplianceReportController {

    private final ComplianceReportService service;

    public ComplianceReportController(ComplianceReportService service) {
        this.service = service;
    }

    @GetMapping("/templates")
    public ApiResult<ComplianceReportApi.ListResult<ComplianceReportApi.ReportTemplate>> templates(
            @RequestParam(required = false) String category) {
        return ApiResult.ok(service.templates(category));
    }

    @PostMapping("/generate")
    public ApiResult<Map<String, Object>> generate(@RequestBody ComplianceReportApi.GenerateReportParams params) {
        return ApiResult.ok(service.generate(params));
    }

    @GetMapping("/generate/{jobId}")
    public ApiResult<ComplianceReportApi.ReportJob> jobStatus(@PathVariable String jobId) {
        return ApiResult.ok(service.getJobStatus(jobId));
    }

    @GetMapping("/history")
    public ApiResult<ComplianceReportApi.ListResult<Map<String, Object>>> history(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String category) {
        return ApiResult.ok(service.history(page, pageSize, category));
    }

    @GetMapping("/subscriptions")
    public ApiResult<ComplianceReportApi.ListResult<ComplianceReportApi.ReportSubscription>> subscriptions() {
        return ApiResult.ok(service.subscriptions());
    }

    @PostMapping("/subscriptions")
    public ApiResult<ComplianceReportApi.ReportSubscription> createSubscription(
            @RequestBody ComplianceReportApi.SubscriptionCreateParams params) {
        return ApiResult.ok(service.createSubscription(params));
    }

    @PutMapping("/subscriptions/{id}")
    public ApiResult<Map<String, Object>> updateSubscription(@PathVariable String id,
                                                             @RequestBody ComplianceReportApi.SubscriptionCreateParams params) {
        return ApiResult.ok(service.updateSubscription(id, params));
    }

    @DeleteMapping("/subscriptions/{id}")
    public ApiResult<Map<String, Object>> deleteSubscription(@PathVariable String id) {
        return ApiResult.ok(service.deleteSubscription(id));
    }

    @GetMapping("/sla-stats")
    public ApiResult<ComplianceReportApi.SlaStats> slaStats() {
        return ApiResult.ok(service.slaStats());
    }

    @GetMapping("/external-submission")
    public ApiResult<Map<String, Object>> externalSubmission() {
        return ApiResult.ok(service.externalSubmission());
    }
}
