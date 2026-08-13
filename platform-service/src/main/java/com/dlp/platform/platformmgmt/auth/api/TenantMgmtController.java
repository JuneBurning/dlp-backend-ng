package com.dlp.platform.platformmgmt.auth.api;

import com.dlp.platform.common.rbac.RequirePermission;
import com.dlp.platform.platformmgmt.auth.service.TenantMgmtService;
import com.dlp.platform.platformmgmt.auth.web.RequestUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 租户管理（对接前端 dlp/platform.ts：/api/dlp/platform/tenants）。 */
@RestController
@RequestMapping("/api/dlp/platform/tenants")
public class TenantMgmtController {

    private final TenantMgmtService service;

    public TenantMgmtController(TenantMgmtService service) {
        this.service = service;
    }

    @GetMapping
    @RequirePermission("system:view")
    public ApiResult<TenantApi.TenantListResponse> list() {
        return ApiResult.ok(service.list());
    }

    @PostMapping
    @RequirePermission("system:edit")
    public ApiResult<TenantApi.TenantNodeDto> create(@Valid @RequestBody TenantApi.CreateTenantPayload payload, HttpServletRequest http) {
        return ApiResult.ok(service.create(payload, RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }

    @PutMapping("/{id}")
    @RequirePermission("system:edit")
    public ApiResult<TenantApi.TenantNodeDto> update(@PathVariable String id, @Valid @RequestBody TenantApi.UpdateTenantPayload payload, HttpServletRequest http) {
        return ApiResult.ok(service.update(id, payload, RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }

    @DeleteMapping("/{id}")
    @RequirePermission("system:edit")
    public ApiResult<TenantApi.TenantDeleteResult> delete(@PathVariable String id, HttpServletRequest http) {
        return ApiResult.ok(service.delete(id, RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }
}
