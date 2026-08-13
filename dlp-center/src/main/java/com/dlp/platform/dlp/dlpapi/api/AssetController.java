package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.AssetService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * DLP 资产控制器（对接 apps/web-antd/src/api/dlp/assets.ts，6 端点）。
 * 资产/软件目录/管控队列/上下文 = 静态；应用管控策略 = JPA。
 */
@RestController
@RequestMapping("/api/dlp/assets")
public class AssetController {

    private final AssetService service;

    public AssetController(AssetService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<Map<String, Object>> list(
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String os,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String user) {
        return ApiResult.ok(service.list(group, keyword, os, riskLevel, status, user));
    }

    @GetMapping("/software/catalog")
    public ApiResult<Map<String, Object>> softwareCatalog(
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String keyword) {
        return ApiResult.ok(service.softwareCatalog(group, keyword));
    }

    @GetMapping("/app-control/queue")
    public ApiResult<Map<String, Object>> appControlQueue(
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String keyword) {
        return ApiResult.ok(service.appControlQueue(group, keyword));
    }

    @GetMapping("/app-control/policies")
    public ApiResult<Map<String, Object>> appControlPolicies(
            @RequestParam(required = false) String group,
            @RequestParam(required = false) String keyword) {
        return ApiResult.ok(service.appControlPolicies(group, keyword));
    }

    @GetMapping("/{id}/context")
    public ApiResult<Map<String, Object>> context(@PathVariable String id) {
        return ApiResult.ok(service.assetContext(id));
    }

    @PostMapping("/app-control/policies")
    public ApiResult<Map<String, Object>> createPolicy(@RequestBody AssetApi.CreateAppControlPolicyPayload payload) {
        return ApiResult.ok(service.createAppControlPolicy(payload));
    }
}
