package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.ZeroTrustDisplayService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 零信任-应用访问控制器（对接 apps/web-antd/src/api/dlp/zero-trust-app-access.ts，3 端点）。
 */
@RestController
@RequestMapping("/api/dlp/zero-trust/app-access")
public class ZeroTrustAppAccessController {

    private final ZeroTrustDisplayService service;

    public ZeroTrustAppAccessController(ZeroTrustDisplayService service) {
        this.service = service;
    }

    @GetMapping("/discovered-apps")
    public ApiResult<Map<String, Object>> discoveredApps(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status) {
        return ApiResult.ok(service.discoveredApps(keyword, category, status));
    }

    @GetMapping("/authorization-decisions")
    public ApiResult<Map<String, Object>> authorizationDecisions(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String decision,
            @RequestParam(required = false) String severity) {
        return ApiResult.ok(service.authorizationDecisions(keyword, decision, severity));
    }

    @GetMapping("/gateway-routes")
    public ApiResult<Map<String, Object>> gatewayRoutes(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String protocol,
            @RequestParam(required = false) String status) {
        return ApiResult.ok(service.apiGatewayRoutes(keyword, protocol, status));
    }
}
