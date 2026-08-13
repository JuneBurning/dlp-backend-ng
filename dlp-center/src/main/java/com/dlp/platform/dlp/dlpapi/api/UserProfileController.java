package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.UserProfileService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 受监控用户风险画像控制器（对接 apps/web-antd/src/api/dlp/users.ts 的 getUserProfileList，1 端点）。
 */
@RestController
@RequestMapping("/api/dlp/user-profiles")
public class UserProfileController {

    private final UserProfileService service;

    public UserProfileController(UserProfileService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<Map<String, Object>> list(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize,
            @RequestParam(required = false) String riskLevel,
            @RequestParam(required = false) Boolean watchlisted,
            @RequestParam(required = false) String keyword) {
        return ApiResult.ok(service.list(page, pageSize, riskLevel, watchlisted, keyword));
    }
}
