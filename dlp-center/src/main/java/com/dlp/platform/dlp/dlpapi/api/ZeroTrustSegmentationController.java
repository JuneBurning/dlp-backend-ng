package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.ZeroTrustDisplayService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 零信任-微隔离/分段控制器（对接 apps/web-antd/src/api/dlp/zero-trust-segmentation.ts，7 端点）。
 */
@RestController
@RequestMapping("/api/dlp/zero-trust/segmentation")
public class ZeroTrustSegmentationController {

    private final ZeroTrustDisplayService service;

    public ZeroTrustSegmentationController(ZeroTrustDisplayService service) {
        this.service = service;
    }

    @GetMapping("/policies")
    public ApiResult<Map<String, Object>> policies(@RequestParam(required = false) String keyword) {
        return ApiResult.ok(service.segmentationPolicies(keyword));
    }

    @PostMapping("/policies")
    public ApiResult<Map<String, Object>> savePolicy(@RequestBody Map<String, Object> payload) {
        return ApiResult.ok(service.saveSegmentationPolicy(payload));
    }

    @GetMapping("/flows")
    public ApiResult<Map<String, Object>> flows(@RequestParam(required = false) String keyword) {
        return ApiResult.ok(service.eastWestFlows(keyword));
    }

    @GetMapping("/flows/{id}")
    public ApiResult<Map<String, Object>> flowDetail(@PathVariable String id) {
        return ApiResult.ok(service.flowDetail(id));
    }

    @GetMapping("/firewall-rules")
    public ApiResult<Map<String, Object>> firewallRules(@RequestParam(required = false) String keyword) {
        return ApiResult.ok(service.firewallRules(keyword));
    }

    @GetMapping("/overview")
    public ApiResult<Map<String, Object>> overview() {
        return ApiResult.ok(service.segmentationOverview());
    }

    @GetMapping("/dependency-graph")
    public ApiResult<Map<String, Object>> dependencyGraph() {
        return ApiResult.ok(service.dependencyGraph());
    }
}
