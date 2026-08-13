package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.ZeroTrustDisplayService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 零信任-身份控制器（对接 apps/web-antd/src/api/dlp/zero-trust-identity.ts，8 端点）。
 */
@RestController
@RequestMapping("/api/dlp/zero-trust/identity")
public class ZeroTrustIdentityController {

    private final ZeroTrustDisplayService service;

    public ZeroTrustIdentityController(ZeroTrustDisplayService service) {
        this.service = service;
    }

    @GetMapping("/credential-health")
    public ApiResult<Map<String, Object>> credentialHealth() { return ApiResult.ok(service.credentialHealth()); }

    @GetMapping("/conditional-access")
    public ApiResult<Map<String, Object>> conditionalAccessRules() { return ApiResult.ok(service.conditionalAccessRules()); }

    @PostMapping("/conditional-access")
    public ApiResult<Map<String, Object>> saveConditionalAccessRule(@RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.saveConditionalAccessRule(payload));
    }

    @GetMapping("/session-assessment")
    public ApiResult<Map<String, Object>> sessionAssessment() { return ApiResult.ok(service.sessionAssessment()); }

    @GetMapping("/adaptive-downgrade")
    public ApiResult<Map<String, Object>> adaptiveDowngrade() { return ApiResult.ok(service.adaptiveDowngrade()); }

    @GetMapping("/pam")
    public ApiResult<Map<String, Object>> pamAccounts() { return ApiResult.ok(service.pamAccounts()); }

    @GetMapping("/byod-management")
    public ApiResult<Map<String, Object>> byodDevices() { return ApiResult.ok(service.byodDevices()); }

    @GetMapping("/device-certificates")
    public ApiResult<Map<String, Object>> deviceCertificates() { return ApiResult.ok(service.deviceCertificates()); }
}
