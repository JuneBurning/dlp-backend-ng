package com.dlp.platform.platformmgmt.auth.api;

import com.dlp.platform.common.rbac.RequirePermission;
import com.dlp.platform.platformmgmt.auth.service.RoleService;
import com.dlp.platform.platformmgmt.auth.web.RequestUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 角色管理（对接前端 dlp/users.ts 角色部分：/api/dlp/roles）。 */
@RestController
@RequestMapping("/api/dlp/roles")
public class RoleController {

    private final RoleService service;

    public RoleController(RoleService service) {
        this.service = service;
    }

    @GetMapping
    @RequirePermission("roles:view")
    public ApiResult<RoleApi.RoleListResult> list() {
        return ApiResult.ok(service.list());
    }

    @PostMapping
    @RequirePermission("roles:create")
    public ApiResult<RoleApi.RoleDto> create(@Valid @RequestBody RoleApi.CreateRolePayload payload, HttpServletRequest http) {
        return ApiResult.ok(service.create(payload, RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }
}
