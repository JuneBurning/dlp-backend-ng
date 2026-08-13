package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.AntivirusService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 杀毒（终端防护）控制器（对接 apps/web-antd/src/api/dlp/antivirus.ts，4 端点）。
 * bootstrap 聚合页数据；actions/policies(save|publish) 为操作类。终端从真实 AgentRegistry 派生。
 */
@RestController
@RequestMapping("/api/dlp/security/antivirus")
public class AntivirusController {

    private final AntivirusService service;

    public AntivirusController(AntivirusService service) {
        this.service = service;
    }

    @GetMapping("/bootstrap")
    public ApiResult<Map<String, Object>> bootstrap() {
        return ApiResult.ok(service.bootstrap());
    }

    @PostMapping("/actions")
    public ApiResult<Map<String, Object>> actions(@RequestBody Map<String, Object> payload) {
        String action = payload == null ? null : String.valueOf(payload.get("action"));
        String target = payload == null ? null : String.valueOf(payload.get("target"));
        String scanType = payload == null ? null : String.valueOf(payload.get("scanType"));
        @SuppressWarnings("unchecked")
        java.util.List<String> ids = payload == null ? null : (java.util.List<String>) payload.get("ids");
        return ApiResult.ok(service.action(action, target, scanType, ids));
    }

    @PostMapping("/policies/save")
    public ApiResult<Map<String, Object>> savePolicy(@RequestBody Map<String, Object> payload) {
        Object policy = payload == null ? null : payload.get("policy");
        return ApiResult.ok(service.savePolicy(policy instanceof Map ? (Map<String, Object>) policy : Map.of()));
    }

    @PostMapping("/policies/publish")
    public ApiResult<Map<String, Object>> publishPolicy(@RequestBody Map<String, Object> payload) {
        Object policy = payload == null ? null : payload.get("policy");
        return ApiResult.ok(service.publishPolicy(policy instanceof Map ? (Map<String, Object>) policy : Map.of()));
    }
}
