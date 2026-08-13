package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.RtrCenterService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * RTR（实时响应）中心控制器（对接 apps/web-antd/src/api/dlp/rtr-center.ts，4 端点）。
 */
@RestController
@RequestMapping("/api/dlp/rtr-center")
public class RtrCenterController {

    private final RtrCenterService service;

    public RtrCenterController(RtrCenterService service) {
        this.service = service;
    }

    @GetMapping("/bootstrap")
    public ApiResult<Map<String, Object>> bootstrap(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String platform,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String status) {
        return ApiResult.ok(service.bootstrap(keyword, platform, severity, status));
    }

    @GetMapping("/sessions/{id}")
    public ApiResult<Map<String, Object>> sessionDetail(@PathVariable String id) {
        return ApiResult.ok(service.sessionDetail(id));
    }

    @PostMapping("/sessions/{id}/action")
    public ApiResult<Map<String, Object>> executeAction(@PathVariable String id,
                                                       @RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.executeAction(id, payload));
    }

    @PostMapping("/batch")
    public ApiResult<Map<String, Object>> batch(@RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.batch(payload));
    }
}
