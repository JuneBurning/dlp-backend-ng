package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.DlpPolicyService;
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
 * DLP 策略控制器（对接 apps/web-antd/src/api/dlp/policies.ts，16 端点）。
 * 全路径 /api/dlp/policies*；统一 ApiResult 信封。export 返 JSON（非 blob）。
 */
@RestController
@RequestMapping("/api/dlp/policies")
public class DlpPolicyController {

    private final DlpPolicyService service;

    public DlpPolicyController(DlpPolicyService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<DlpPolicyApi.DlpPolicyListResponse> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String mode) {
        Integer p = pageNum != null ? pageNum : page;
        return ApiResult.ok(service.list(p, pageSize, keyword, type, mode));
    }

    @GetMapping("/templates")
    public ApiResult<Map<String, Object>> templates(
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String keyword) {
        List<DlpPolicyApi.DlpPolicyTemplate> items = service.templates(group, keyword);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        r.put("total", (long) items.size());
        return ApiResult.ok(r);
    }

    @GetMapping("/{id}")
    public ApiResult<DlpPolicyApi.DlpPolicy> detail(@PathVariable String id) {
        return ApiResult.ok(service.detail(id));
    }

    @GetMapping("/{id}/versions")
    public ApiResult<DlpPolicyApi.VersionListResult> versions(@PathVariable String id) {
        return ApiResult.ok(service.versions(id));
    }

    @GetMapping("/{id}/action-context")
    public ApiResult<DlpPolicyApi.DlpPolicyActionContext> actionContext(@PathVariable String id) {
        return ApiResult.ok(service.actionContext(id));
    }

    @GetMapping("/{id}/export")
    public ApiResult<Map<String, Object>> exportPolicy(@PathVariable String id) {
        return ApiResult.ok(service.exportPolicy(id));
    }

    @PostMapping
    public ApiResult<DlpPolicyApi.DlpPolicy> create(@RequestBody DlpPolicyApi.DlpPolicyPayload payload) {
        return ApiResult.ok(service.create(payload));
    }

    @PostMapping("/import")
    public ApiResult<Map<String, Object>> importPolicies(@RequestBody DlpPolicyApi.DlpPolicyImportPayload payload) {
        return ApiResult.ok(service.importPolicies(payload));
    }

    @PostMapping("/batch-status")
    public ApiResult<Map<String, Object>> batchStatus(@RequestBody DlpPolicyApi.DlpPolicyBatchStatusPayload payload) {
        return ApiResult.ok(service.batchStatus(payload));
    }

    @PutMapping("/{id}")
    public ApiResult<DlpPolicyApi.DlpPolicy> update(@PathVariable String id,
                                                     @RequestBody DlpPolicyApi.DlpPolicyPayload payload) {
        return ApiResult.ok(service.update(id, payload));
    }

    @DeleteMapping("/{id}")
    public ApiResult<Map<String, Object>> delete(@PathVariable String id) {
        return ApiResult.ok(service.delete(id));
    }

    @PutMapping("/{id}/enable")
    public ApiResult<DlpPolicyApi.DlpPolicy> enable(@PathVariable String id) {
        return ApiResult.ok(service.enable(id));
    }

    @PutMapping("/{id}/disable")
    public ApiResult<DlpPolicyApi.DlpPolicy> disable(@PathVariable String id) {
        return ApiResult.ok(service.disable(id));
    }

    @PostMapping("/{id}/publish")
    public ApiResult<Map<String, Object>> publish(@PathVariable String id,
                                                  @RequestBody(required = false) PublishPayload payload) {
        String changeLog = payload == null ? null : payload.changeLog();
        return ApiResult.ok(service.publish(id, changeLog));
    }

    @PostMapping("/{id}/rollback")
    public ApiResult<Map<String, Object>> rollback(@PathVariable String id,
                                                   @RequestBody RollbackPayload payload) {
        return ApiResult.ok(service.rollback(id, payload.targetVersion(), payload.changeLog()));
    }

    @PostMapping("/{id}/clone")
    public ApiResult<DlpPolicyApi.DlpPolicy> clone(@PathVariable String id,
                                                   @RequestBody(required = false) ClonePayload payload) {
        String name = payload == null ? null : payload.policyName();
        return ApiResult.ok(service.clone(id, name));
    }

    public record PublishPayload(String changeLog) {
    }

    public record RollbackPayload(String changeLog, Integer targetVersion) {
    }

    public record ClonePayload(String policyName) {
    }
}
