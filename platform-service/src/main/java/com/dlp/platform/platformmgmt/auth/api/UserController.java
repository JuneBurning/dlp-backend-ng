package com.dlp.platform.platformmgmt.auth.api;

import com.dlp.platform.common.rbac.RequirePermission;
import com.dlp.platform.platformmgmt.auth.service.UserService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 用户管理（对接前端 dlp/users.ts：/api/dlp/users）。 */
@RestController
@RequestMapping("/api/dlp/users")
public class UserController {

    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @GetMapping
    @RequirePermission("users:view")
    public ApiResult<UserApi.UserListResult> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String mfaEnabled) {
        return ApiResult.ok(service.list(
                page == null ? 1 : page,
                pageSize == null ? 20 : pageSize,
                keyword, role, status, mfaEnabled));
    }

    @GetMapping("/{id}")
    @RequirePermission("users:view")
    public ApiResult<UserApi.SystemUser> getById(@PathVariable String id) {
        return ApiResult.ok(service.getById(id));
    }

    @PostMapping
    @RequirePermission("users:create")
    public ApiResult<UserApi.SystemUser> create(@Valid @RequestBody UserApi.CreateUserPayload payload, HttpServletRequest http) {
        return ApiResult.ok(service.create(payload, RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }

    @PutMapping("/{id}")
    @RequirePermission("users:edit")
    public ApiResult<UserApi.SystemUser> update(@PathVariable String id, @RequestBody UserApi.UpdateUserPayload payload, HttpServletRequest http) {
        return ApiResult.ok(service.update(id, payload, RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }

    @DeleteMapping("/{id}")
    @RequirePermission("users:delete")
    public ApiResult<Void> delete(@PathVariable String id, HttpServletRequest http) {
        service.delete(id, RequestUtil.clientIp(http), RequestUtil.userAgent(http));
        return ApiResult.ok();
    }

    /** 分配角色给用户（Req 12.3/12.4，替代旧 /api/platform/roles/assign）。 */
    @PostMapping("/{id}/roles")
    @RequirePermission("users:edit")
    public ApiResult<UserApi.AssignRolesResult> assignRoles(@PathVariable String id,
                                                            @Valid @RequestBody UserApi.AssignRolesPayload payload,
                                                            HttpServletRequest http) {
        return ApiResult.ok(service.assignRolesToUser(id, payload.roleIds(), RequestUtil.clientIp(http), RequestUtil.userAgent(http)));
    }
}
