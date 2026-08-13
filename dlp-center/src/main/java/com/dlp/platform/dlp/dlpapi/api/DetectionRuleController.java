package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.DetectionRuleService;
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
 * DLP 检测规则控制器（对接 apps/web-antd/src/api/dlp/detection-rules.ts，9 端点）。
 * 规则 CRUD = JPA；测试 = PolicyRuleMatcher + 正则。
 */
@RestController
@RequestMapping("/api/dlp/detection-rules")
public class DetectionRuleController {

    private final DetectionRuleService service;

    public DetectionRuleController(DetectionRuleService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<DetectionRuleApi.RuleListResponse> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String groupId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String dataSource,
            @RequestParam(required = false) String lifecycle,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.list(keyword, type, groupId, status, dataSource, lifecycle, severity, page, pageSize));
    }

    @GetMapping("/groups")
    public ApiResult<DetectionRuleApi.GroupListResult> groups() {
        return ApiResult.ok(service.groups());
    }

    @PostMapping
    public ApiResult<DetectionRuleApi.DetectionRule> create(@RequestBody DetectionRuleApi.CreateRulePayload payload) {
        return ApiResult.ok(service.create(payload));
    }

    @PostMapping("/test")
    public ApiResult<DetectionRuleApi.RuleTestResult> test(@RequestBody DetectionRuleApi.TestRulePayload payload) {
        return ApiResult.ok(service.test(payload));
    }

    @PutMapping("/{id}")
    public ApiResult<Map<String, Object>> update(@PathVariable String id,
                                                 @RequestBody DetectionRuleApi.UpdateRulePayload payload) {
        return ApiResult.ok(service.update(id, payload));
    }

    @PutMapping("/{id}/toggle")
    public ApiResult<Map<String, Object>> toggle(@PathVariable String id,
                                                  @RequestBody Map<String, Object> body) {
        boolean enabled = body != null && Boolean.TRUE.equals(body.get("enabled"));
        return ApiResult.ok(service.toggle(id, enabled));
    }

    @DeleteMapping("/{id}")
    public ApiResult<Map<String, Object>> delete(@PathVariable String id) {
        return ApiResult.ok(service.delete(id));
    }

    @GetMapping("/{id}/versions")
    public ApiResult<DetectionRuleApi.VersionListResult> versions(@PathVariable String id) {
        return ApiResult.ok(service.versions(id));
    }

    @PostMapping("/{id}/exceptions")
    public ApiResult<DetectionRuleApi.RuleException> createException(@PathVariable String id,
                                                                     @RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.createException(id, payload));
    }
}
