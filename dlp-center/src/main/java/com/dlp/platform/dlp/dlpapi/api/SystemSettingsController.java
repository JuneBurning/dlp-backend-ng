package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.SystemSettingsService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 平台设置控制器（对接 apps/web-antd/src/api/dlp/system-settings.ts，17 端点）。
 * SMTP/LDAP/SIEM/Webhook/保留策略/许可证/健康。配置内存态，健康检查派生真实指标。
 */
@RestController
@RequestMapping("/api/dlp/settings")
public class SystemSettingsController {

    private final SystemSettingsService service;

    public SystemSettingsController(SystemSettingsService service) {
        this.service = service;
    }

    // ---- SMTP ----
    @GetMapping("/smtp")
    public ApiResult<Map<String, Object>> getSmtp() { return ApiResult.ok(service.getSmtp()); }
    @PutMapping("/smtp")
    public ApiResult<Map<String, Object>> saveSmtp(@RequestBody Map<String, Object> data) { return ApiResult.ok(service.saveSmtp(data)); }
    @PostMapping("/smtp/test")
    public ApiResult<Map<String, Object>> testSmtp() { return ApiResult.ok(service.testSmtp()); }

    // ---- LDAP ----
    @GetMapping("/ldap")
    public ApiResult<Map<String, Object>> getLdap() { return ApiResult.ok(service.getLdap()); }
    @PutMapping("/ldap")
    public ApiResult<Map<String, Object>> saveLdap(@RequestBody Map<String, Object> data) { return ApiResult.ok(service.saveLdap(data)); }
    @PostMapping("/ldap/test")
    public ApiResult<Map<String, Object>> testLdap() { return ApiResult.ok(service.testLdap()); }
    @PostMapping("/ldap/sync")
    public ApiResult<Map<String, Object>> syncLdap() { return ApiResult.ok(service.syncLdap()); }

    // ---- SIEM ----
    @GetMapping("/siem")
    public ApiResult<Map<String, Object>> getSiem() { return ApiResult.ok(service.getSiem()); }
    @PutMapping("/siem")
    public ApiResult<Map<String, Object>> saveSiem(@RequestBody Map<String, Object> data) { return ApiResult.ok(service.saveSiem(data)); }

    // ---- Webhooks ----
    @GetMapping("/webhooks")
    public ApiResult<Map<String, Object>> listWebhooks() { return ApiResult.ok(service.listWebhooks()); }
    @PostMapping("/webhooks")
    public ApiResult<Map<String, Object>> createWebhook(@RequestBody Map<String, Object> data) { return ApiResult.ok(service.createWebhook(data)); }
    @PutMapping("/webhooks/{id}")
    public ApiResult<Map<String, Object>> updateWebhook(@PathVariable String id, @RequestBody Map<String, Object> data) { return ApiResult.ok(service.updateWebhook(id, data)); }
    @DeleteMapping("/webhooks/{id}")
    public ApiResult<Map<String, Object>> deleteWebhook(@PathVariable String id) { return ApiResult.ok(service.deleteWebhook(id)); }
    @PostMapping("/webhooks/{id}/test")
    public ApiResult<Map<String, Object>> testWebhook(@PathVariable String id) { return ApiResult.ok(service.testWebhook(id)); }

    // ---- Retention ----
    @GetMapping("/retention")
    public ApiResult<Map<String, Object>> getRetention() { return ApiResult.ok(service.getRetention()); }
    @PutMapping("/retention")
    public ApiResult<Map<String, Object>> saveRetention(@RequestBody Map<String, Object> data) { return ApiResult.ok(service.saveRetention(data)); }

    // ---- License & Health ----
    @GetMapping("/license")
    public ApiResult<Map<String, Object>> getLicense() { return ApiResult.ok(service.getLicense()); }
    @GetMapping("/health")
    public ApiResult<Map<String, Object>> getHealth() { return ApiResult.ok(service.getHealth()); }
}
