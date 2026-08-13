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
 * 零信任-持续评估控制器（对接 apps/web-antd/src/api/dlp/zero-trust-continuous.ts，3 端点）。
 */
@RestController
@RequestMapping("/api/dlp/zero-trust/continuous")
public class ZeroTrustContinuousController {

    private final ZeroTrustDisplayService service;

    public ZeroTrustContinuousController(ZeroTrustDisplayService service) {
        this.service = service;
    }

    @GetMapping("/adjustment-sessions")
    public ApiResult<Map<String, Object>> adjustmentSessions(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.adjustmentSessions(page, pageSize));
    }

    @GetMapping("/downgrade-events")
    public ApiResult<Map<String, Object>> downgradeEvents(
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.downgradeEvents(severity, page, pageSize));
    }

    @GetMapping("/downgrade-events/{id}")
    public ApiResult<Map<String, Object>> downgradeEventDetail(@PathVariable String id) {
        return ApiResult.ok(service.downgradeEventDetail(id));
    }
}
