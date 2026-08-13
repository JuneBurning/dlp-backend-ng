package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.EntityMasterService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 被保护实体主数据控制器（对接 apps/web-antd/src/api/dlp/entity-master.ts，6 端点）。
 */
@RestController
@RequestMapping("/api/dlp/entity-master")
public class EntityMasterController {

    private final EntityMasterService service;

    public EntityMasterController(EntityMasterService service) {
        this.service = service;
    }

    @GetMapping("/stats")
    public ApiResult<Map<String, Object>> stats() {
        return ApiResult.ok(service.stats());
    }

    @GetMapping("/identities")
    public ApiResult<Map<String, Object>> identities(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return ApiResult.ok(service.identities(keyword, status));
    }

    @GetMapping("/devices")
    public ApiResult<Map<String, Object>> devices(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String agentStatus) {
        return ApiResult.ok(service.devices(keyword, agentStatus));
    }

    @GetMapping("/accounts")
    public ApiResult<Map<String, Object>> accounts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type) {
        return ApiResult.ok(service.accounts(keyword, type));
    }

    @GetMapping("/links")
    public ApiResult<Map<String, Object>> links(@RequestParam(required = false) String confirmed) {
        return ApiResult.ok(service.links(confirmed));
    }

    @PostMapping("/links/{id}/confirm")
    public ApiResult<Map<String, Object>> confirmLink(@PathVariable String id) {
        return ApiResult.ok(service.confirmLink(id));
    }
}
