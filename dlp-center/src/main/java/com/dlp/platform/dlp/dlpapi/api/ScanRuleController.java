package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.ScanRuleService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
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
 * DLP 扫描规则包控制器（对接 apps/web-antd/src/api/dlp/scan-rules.ts，13 端点）。
 * 规则包 CRUD = JPA；测试 = PolicyRuleMatcher；导出 = JSON BLOB（ResponseEntity，不套 ApiResult）。
 */
@RestController
@RequestMapping("/api/dlp/scan-rules/packs")
public class ScanRuleController {

    private final ScanRuleService service;

    public ScanRuleController(ScanRuleService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<ScanRuleApi.RulePackListResponse> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status) {
        return ApiResult.ok(service.list(keyword, category, status));
    }

    @GetMapping("/{id}")
    public ApiResult<ScanRuleApi.RulePack> detail(@PathVariable String id) {
        return ApiResult.ok(service.detail(id));
    }

    @PostMapping
    public ApiResult<ScanRuleApi.RulePack> create(@RequestBody ScanRuleApi.CreateRulePackPayload payload) {
        return ApiResult.ok(service.create(payload));
    }

    @PostMapping("/import")
    public ApiResult<ScanRuleApi.RulePack> importPack(@RequestBody Map<String, String> body) {
        return ApiResult.ok(service.importRulePack(body == null ? null : body.get("json")));
    }

    @PutMapping("/{id}")
    public ApiResult<Map<String, Object>> update(@PathVariable String id,
                                                 @RequestBody ScanRuleApi.UpdateRulePackPayload payload) {
        return ApiResult.ok(service.update(id, payload));
    }

    @DeleteMapping("/{id}")
    public ApiResult<Map<String, Object>> delete(@PathVariable String id) {
        return ApiResult.ok(service.delete(id));
    }

    @PostMapping("/{id}/publish")
    public ApiResult<Map<String, Object>> publish(@PathVariable String id,
                                                   @RequestBody Map<String, String> body) {
        return ApiResult.ok(service.publish(id, body == null ? null : body.get("targetStatus")));
    }

    @PostMapping("/{id}/test")
    public ApiResult<ScanRuleApi.TestResult> test(@PathVariable String id,
                                                  @RequestBody Map<String, String> body) {
        return ApiResult.ok(service.test(id, body == null ? null : body.get("sampleText")));
    }

    @GetMapping("/{id}/versions")
    public ApiResult<ScanRuleApi.RuleVersionListResponse> versions(@PathVariable String id) {
        return ApiResult.ok(service.versions(id));
    }

    @PostMapping("/{id}/clone")
    public ApiResult<ScanRuleApi.RulePack> clone(@PathVariable String id,
                                                 @RequestBody Map<String, String> body) {
        return ApiResult.ok(service.clone(id, body == null ? null : body.get("name")));
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> exportPack(@PathVariable String id) {
        byte[] bytes = service.exportJson(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "application/octet-stream")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=rulepack-" + id + ".json")
                .body(bytes);
    }

    @GetMapping("/{id}/diff")
    public ApiResult<Map<String, Object>> diff(@PathVariable String id,
                                               @RequestParam String leftVersion,
                                               @RequestParam String rightVersion) {
        return ApiResult.ok(service.diff(id, leftVersion, rightVersion));
    }

    @PostMapping("/{id}/rollback")
    public ApiResult<Map<String, Object>> rollback(@PathVariable String id,
                                                    @RequestBody Map<String, String> body) {
        return ApiResult.ok(service.rollback(id, body == null ? null : body.get("version")));
    }
}
