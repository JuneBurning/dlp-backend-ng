package com.dlp.platform.compliance.report.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.compliance.report.service.ReportService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报表域 REST 接口（design.md §3.11 报表模板/调度）。
 * 网关路由 /api/dlp/reports/* → compliance-service（见 GatewayRouteRegistry）。
 * - GET    /api/dlp/reports/templates                报表模板列表（?category=）
 * - POST   /api/dlp/reports/generate                 生成报表（返回 jobId）
 * - GET    /api/dlp/reports/generate/{jobId}          查询生成进度
 * - GET    /api/dlp/reports/history                   历史报表（?page&pageSize&category=）
 * - GET    /api/dlp/reports/subscriptions             订阅列表
 * - POST   /api/dlp/reports/subscriptions             创建订阅
 * - PUT    /api/dlp/reports/subscriptions/{id}        更新订阅（含启用/禁用）
 * - DELETE /api/dlp/reports/subscriptions/{id}        删除订阅
 */
@RestController
@RequestMapping("/api/dlp/reports")
public class ReportController {

    private final ReportService service;

    public ReportController(ReportService service) {
        this.service = service;
    }

    @GetMapping("/templates")
    public ApiResult<Map<String, Object>> templates(@RequestParam(required = false) String category) {
        List<ReportApi.ReportTemplate> items = service.listTemplates(category);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        r.put("total", items.size());
        return ApiResult.ok(r);
    }

    @PostMapping("/generate")
    public ApiResult<Map<String, Object>> generate(@Valid @RequestBody ReportApi.GenerateReportRequest req) {
        String jobId = service.generate(req);
        return ApiResult.ok(Map.of("jobId", jobId));
    }

    @GetMapping("/generate/{jobId}")
    public ApiResult<ReportApi.ReportJob> jobStatus(@PathVariable String jobId) {
        return ApiResult.ok(service.getJobStatus(jobId));
    }

    @GetMapping("/history")
    public ApiResult<Map<String, Object>> history(@RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer pageSize,
                                                  @RequestParam(required = false) String category) {
        return ApiResult.ok(service.listHistory(page, pageSize, category));
    }

    @GetMapping("/subscriptions")
    public ApiResult<Map<String, Object>> subscriptions() {
        List<ReportApi.ReportSubscription> items = service.listSubscriptions();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        r.put("total", items.size());
        return ApiResult.ok(r);
    }

    @PostMapping("/subscriptions")
    public ApiResult<ReportApi.ReportSubscription> createSubscription(@Valid @RequestBody ReportApi.SubscriptionRequest req) {
        return ApiResult.ok(service.createSubscription(req));
    }

    @PutMapping("/subscriptions/{id}")
    public ApiResult<Map<String, Object>> updateSubscription(@PathVariable String id,
                                                             @RequestBody ReportApi.SubscriptionRequest req) {
        return ApiResult.ok(service.updateSubscription(id, req));
    }

    @DeleteMapping("/subscriptions/{id}")
    public ApiResult<Map<String, Object>> deleteSubscription(@PathVariable String id) {
        return ApiResult.ok(service.deleteSubscription(id));
    }
}
