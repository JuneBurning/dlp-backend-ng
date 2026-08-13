package com.dlp.platform.xdr.xdrapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.xdr.xdrapi.service.XdrFrontendService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * XDR 威胁狩猎控制器（4 端点，GET）。
 * /api/dlp/xdr/hunting/{dashboard,my-queries,shared-queries,mitre}
 */
@RestController
@RequestMapping("/api/dlp/xdr/hunting")
public class XdrHuntingController {

    private final XdrFrontendService service;

    public XdrHuntingController(XdrFrontendService service) {
        this.service = service;
    }

    @GetMapping("/dashboard")
    public ApiResult<Map<String, Object>> dashboard() {
        return ApiResult.ok(service.huntingDashboard());
    }

    @GetMapping("/my-queries")
    public ApiResult<Map<String, Object>> myQueries() {
        return ApiResult.ok(service.huntingQueries());
    }

    @GetMapping("/shared-queries")
    public ApiResult<Map<String, Object>> sharedQueries(@RequestParam(required = false) String category,
                                                        @RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) String language) {
        return ApiResult.ok(service.sharedQueries(category, keyword, language));
    }

    @GetMapping("/mitre")
    public ApiResult<Map<String, Object>> mitre() {
        return ApiResult.ok(service.mitre());
    }
}
