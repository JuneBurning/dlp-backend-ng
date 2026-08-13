package com.dlp.platform.platformmgmt.auth.api;

import com.dlp.platform.platformmgmt.auth.service.UserAccessService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前用户信息（对接前端 core/user.ts：GET /api/user/info、POST /api/user/password/change）。 */
@RestController
@RequestMapping("/api/user")
public class UserInfoController {

    private final UserAccessService userAccessService;

    public UserInfoController(UserAccessService userAccessService) {
        this.userAccessService = userAccessService;
    }

    @GetMapping("/info")
    public ApiResult<AuthApi.UserInfo> info() {
        return ApiResult.ok(userAccessService.currentUserInfo());
    }

    /** 个人中心修改密码（自服务，filter 已鉴权，无需 @RequirePermission）。 */
    @PostMapping("/password/change")
    public ApiResult<Void> changePassword(@RequestBody AuthApi.ChangePasswordRequest req) {
        userAccessService.changePassword(req);
        return ApiResult.ok(null);
    }
}
