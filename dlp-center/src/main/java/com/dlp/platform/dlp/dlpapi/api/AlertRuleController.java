package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.AlertRuleService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 告警规则控制器（对接 apps/web-antd/src/api/dlp/alert-rules.ts，14 端点）。
 * 规则 CRUD + 版本回滚 = JPA（PostgreSQL）。
 */
@RestController
@RequestMapping("/api/dlp/alert-rules")
public class AlertRuleController {

    private final AlertRuleService service;

    public AlertRuleController(AlertRuleService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<AlertRuleApi.AlertRuleListResponse> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String lifecycle,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.list(keyword, type, severity, source, lifecycle, status, page, pageSize));
    }

    @GetMapping("/{id}")
    public ApiResult<AlertRuleApi.AlertRule> detail(@PathVariable String id) {
        return ApiResult.ok(service.detail(id));
    }

    @PostMapping
    public ApiResult<AlertRuleApi.AlertRule> create(@RequestBody AlertRuleApi.CreateAlertRulePayload payload) {
        return ApiResult.ok(service.create(payload));
    }

    @PutMapping("/{id}")
    public ApiResult<Map<String, Object>> update(@PathVariable String id,
                                                 @RequestBody AlertRuleApi.CreateAlertRulePayload payload) {
        return ApiResult.ok(service.update(id, payload));
    }

    @DeleteMapping("/{id}")
    public ApiResult<Map<String, Object>> delete(@PathVariable String id) {
        return ApiResult.ok(service.delete(id));
    }

    @PutMapping("/{id}/toggle")
    public ApiResult<Map<String, Object>> toggle(@PathVariable String id,
                                                 @RequestBody Map<String, Object> body) {
        boolean enabled = body != null && Boolean.TRUE.equals(body.get("enabled"));
        return ApiResult.ok(service.toggle(id, enabled));
    }

    @PutMapping("/{id}/lifecycle")
    public ApiResult<Map<String, Object>> lifecycle(@PathVariable String id,
                                                    @RequestBody Map<String, Object> body) {
        String lc = body == null ? null : String.valueOf(body.get("lifecycle"));
        return ApiResult.ok(service.changeLifecycle(id, lc));
    }

    @PostMapping("/{id}/test")
    public ApiResult<AlertRuleApi.AlertRuleTestResult> test(@PathVariable String id,
                                                            @RequestBody(required = false) Map<String, Object> body) {
        String timeRange = body == null ? null : String.valueOf(body.get("timeRange"));
        return ApiResult.ok(service.test(id, timeRange));
    }

    @GetMapping("/{id}/versions")
    public ApiResult<List<AlertRuleApi.RuleVersion>> versions(@PathVariable String id) {
        return ApiResult.ok(service.versions(id));
    }

    @PostMapping("/{id}/rollback")
    public ApiResult<AlertRuleApi.AlertRule> rollback(@PathVariable String id,
                                                     @RequestBody Map<String, Object> body) {
        int version = body == null ? 0 : ((Number) body.getOrDefault("version", 0)).intValue();
        return ApiResult.ok(service.rollback(id, version));
    }

    @PutMapping("/batch/toggle")
    public ApiResult<AlertRuleApi.BatchOperationResult> batchToggle(@RequestBody AlertRuleApi.BatchTogglePayload payload) {
        return ApiResult.ok(service.batchToggle(payload));
    }

    @PostMapping("/batch/delete")
    public ApiResult<AlertRuleApi.BatchOperationResult> batchDelete(@RequestBody AlertRuleApi.BatchDeletePayload payload) {
        return ApiResult.ok(service.batchDelete(payload));
    }

    @PostMapping("/export")
    public ApiResult<AlertRuleApi.ExportResult> export(@RequestBody(required = false) AlertRuleApi.ExportPayload payload) {
        List<String> ids = payload == null ? List.of() : payload.ids();
        return ApiResult.ok(service.exportRules(ids));
    }

    @PostMapping("/import")
    public ApiResult<AlertRuleApi.ImportResult> importRules(@RequestBody AlertRuleApi.ImportPayload payload) {
        return ApiResult.ok(service.importRules(payload));
    }
}
