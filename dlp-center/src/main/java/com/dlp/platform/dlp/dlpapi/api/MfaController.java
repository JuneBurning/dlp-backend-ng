package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.MfaService;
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
 * MFA 管理控制器（对接 apps/web-antd/src/api/dlp/user-mgmt-ext.ts 的 MFA/IP 白名单，7 端点）。
 */
@RestController
@RequestMapping("/api/dlp/mfa")
public class MfaController {

    private final MfaService service;

    public MfaController(MfaService service) {
        this.service = service;
    }

    @GetMapping("/users")
    public ApiResult<Map<String, Object>> users(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String mfaType,
            @RequestParam(required = false) String roleId,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.users(keyword, mfaType, roleId, page, pageSize));
    }

    @PostMapping("/users/{userId}/reset")
    public ApiResult<Map<String, Object>> reset(@PathVariable String userId) {
        return ApiResult.ok(service.reset(userId));
    }

    @GetMapping("/policies")
    public ApiResult<Map<String, Object>> policies() {
        return ApiResult.ok(service.policies());
    }

    @PutMapping("/policies/{roleId}")
    public ApiResult<Map<String, Object>> updatePolicy(@PathVariable String roleId,
                                                      @RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.updatePolicy(roleId, payload));
    }

    @GetMapping("/ip-whitelist")
    public ApiResult<Map<String, Object>> listIpWhitelist(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.listIpWhitelist(page, pageSize));
    }

    @PostMapping("/ip-whitelist")
    public ApiResult<Map<String, Object>> addIpWhitelist(@RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.addIpWhitelist(payload));
    }

    @DeleteMapping("/ip-whitelist/{id}")
    public ApiResult<Map<String, Object>> deleteIpWhitelist(@PathVariable String id) {
        return ApiResult.ok(service.deleteIpWhitelist(id));
    }
}
