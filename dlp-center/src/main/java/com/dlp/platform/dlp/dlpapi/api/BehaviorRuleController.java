package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.BehaviorRuleService;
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
 * 行为规则控制器（对接 apps/web-antd/src/api/dlp/behavior-rules.ts，5 端点）。
 * 规则主体存 PostgreSQL JSON 列；前端在无此端点时回退到 /dlp/policies，本端点提供后直接命中。
 */
@RestController
@RequestMapping("/api/dlp/behavior-rules")
public class BehaviorRuleController {

    private final BehaviorRuleService service;

    public BehaviorRuleController(BehaviorRuleService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<Map<String, Object>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.list(keyword, channel, status, page, pageSize));
    }

    @PostMapping
    public ApiResult<Map<String, Object>> create(@RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.create(payload));
    }

    @PutMapping("/{id}")
    public ApiResult<Map<String, Object>> update(@PathVariable String id,
                                                 @RequestBody Map<String, Object> payload) {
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
}
