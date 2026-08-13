package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.PlatformOpsService;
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
 * 平台运维控制器（对接 apps/web-antd/src/api/dlp/platform.ts 的集成/权限边界/订阅，9 端点）。
 * base /api/dlp/platform，与 TenantMgmtController(/tenants)、PlatformAgentController(/agents) 共存。
 */
@RestController
@RequestMapping("/api/dlp/platform")
public class PlatformOpsController {

    private final PlatformOpsService service;

    public PlatformOpsController(PlatformOpsService service) {
        this.service = service;
    }

    // ---- integrations ----
    @GetMapping("/integrations")
    public ApiResult<Map<String, Object>> integrations(@RequestParam(required = false) String type) {
        return ApiResult.ok(service.integrations(type));
    }

    @GetMapping("/integrations/{type}")
    public ApiResult<Map<String, Object>> integrationModule(@PathVariable String type) {
        return ApiResult.ok(service.integrationModule(type));
    }

    @PostMapping("/integrations")
    public ApiResult<Map<String, Object>> createIntegration(@RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.createIntegration(payload));
    }

    @PostMapping("/integrations/{id}/test")
    public ApiResult<Map<String, Object>> testIntegration(@PathVariable String id) {
        return ApiResult.ok(service.testIntegration(id));
    }

    @PostMapping("/integrations/{id}/sync")
    public ApiResult<Map<String, Object>> syncIntegration(@PathVariable String id) {
        return ApiResult.ok(service.syncIntegration(id));
    }

    // ---- permission-boundary ----
    @GetMapping("/permission-boundary")
    public ApiResult<Map<String, Object>> permissionBoundary() {
        return ApiResult.ok(service.permissionBoundary());
    }

    // ---- subscription ----
    @GetMapping("/subscription")
    public ApiResult<Map<String, Object>> subscription(@RequestParam(required = false) String productKey) {
        return ApiResult.ok(service.subscription(productKey));
    }

    @PostMapping("/subscription/renew")
    public ApiResult<Map<String, Object>> renew(@RequestBody Map<String, Object> body) {
        String planId = body == null ? null : String.valueOf(body.get("planId"));
        return ApiResult.ok(service.renewSubscription(planId));
    }

    @PostMapping("/subscription/addon")
    public ApiResult<Map<String, Object>> purchaseAddon(@RequestBody Map<String, Object> body) {
        String addonId = body == null ? null : String.valueOf(body.get("addonId"));
        return ApiResult.ok(service.purchaseAddon(addonId));
    }

    @PutMapping("/subscription/auto-renew")
    public ApiResult<Map<String, Object>> toggleAutoRenew(@RequestBody Map<String, Object> body) {
        boolean enabled = body != null && Boolean.TRUE.equals(body.get("enabled"));
        return ApiResult.ok(service.toggleAutoRenew(enabled));
    }
}
