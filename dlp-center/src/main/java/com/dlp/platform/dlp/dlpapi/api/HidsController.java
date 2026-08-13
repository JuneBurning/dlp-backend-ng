package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.HidsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * HIDS（主机入侵检测）控制器（对接 apps/web-antd/src/api/dlp/hids.ts，6 端点）。
 */
@RestController
@RequestMapping("/api/dlp/hids")
public class HidsController {

    private final HidsService service;

    public HidsController(HidsService service) {
        this.service = service;
    }

    @GetMapping("/bootstrap")
    public ApiResult<Map<String, Object>> bootstrap() {
        return ApiResult.ok(service.bootstrap());
    }

    @GetMapping("/detections/{id}")
    public ApiResult<Map<String, Object>> detail(@PathVariable String id) {
        return ApiResult.ok(service.detail(id));
    }

    @PostMapping("/policies/save")
    public ApiResult<Map<String, Object>> savePolicy(@RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.savePolicy(extractPolicy(payload)));
    }

    @PostMapping("/policies/publish")
    public ApiResult<Map<String, Object>> publishPolicy(@RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.publishPolicy(extractPolicy(payload)));
    }

    @PostMapping("/policies/clone")
    public ApiResult<Map<String, Object>> clonePolicy(@RequestBody Map<String, Object> payload) {
        String id = payload == null ? null : String.valueOf(payload.get("id"));
        String name = payload == null ? null : String.valueOf(payload.get("name"));
        return ApiResult.ok(service.clonePolicy(id, "null".equals(name) ? null : name));
    }

    @PostMapping("/actions")
    public ApiResult<Map<String, Object>> actions(@RequestBody Map<String, Object> payload) {
        String action = payload == null ? null : String.valueOf(payload.get("action"));
        String target = payload == null ? null : String.valueOf(payload.get("target"));
        String type = payload == null ? null : String.valueOf(payload.get("type"));
        return ApiResult.ok(service.action(action, "null".equals(target) ? null : target, "null".equals(type) ? null : type));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> extractPolicy(Map<String, Object> payload) {
        if (payload == null) return Map.of();
        Object p = payload.get("policy");
        return p instanceof Map ? (Map<String, Object>) p : Map.of();
    }
}
