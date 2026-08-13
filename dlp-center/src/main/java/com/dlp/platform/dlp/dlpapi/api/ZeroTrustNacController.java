package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.ZeroTrustDisplayService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 零信任-NAC 准入门控制器（对接 apps/web-antd/src/api/dlp/zero-trust-nac.ts，4 端点）。
 */
@RestController
@RequestMapping("/api/dlp/zero-trust/nac")
public class ZeroTrustNacController {

    private final ZeroTrustDisplayService service;

    public ZeroTrustNacController(ZeroTrustDisplayService service) {
        this.service = service;
    }

    @GetMapping("/terminals")
    public ApiResult<Map<String, Object>> terminals(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String admissionState,
            @RequestParam(required = false) String compliance) {
        return ApiResult.ok(service.nacTerminals(keyword, admissionState, compliance));
    }

    @GetMapping("/overview")
    public ApiResult<Map<String, Object>> overview() {
        return ApiResult.ok(service.nacOverview());
    }

    @GetMapping("/terminals/{id}")
    public ApiResult<Map<String, Object>> terminalDetail(@PathVariable String id) {
        return ApiResult.ok(service.nacTerminalDetail(id));
    }

    @GetMapping("/admission-policies")
    public ApiResult<Map<String, Object>> admissionPolicies() {
        return ApiResult.ok(service.admissionPolicies());
    }
}
