package com.dlp.platform.xdr.xdrapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.xdr.xdrapi.service.XdrFrontendService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * XDR 告警中心控制器（4 端点，GET）。
 * /api/dlp/xdr/alerts/{realtime,queue,correlation,rules}
 */
@RestController
@RequestMapping("/api/dlp/xdr/alerts")
public class XdrAlertCenterController {

    private final XdrFrontendService service;

    public XdrAlertCenterController(XdrFrontendService service) {
        this.service = service;
    }

    @GetMapping("/realtime")
    public ApiResult<Map<String, Object>> realtime(@RequestParam Map<String, String> params) {
        return ApiResult.ok(service.realtime(new LinkedHashMap<String, Object>(params)));
    }

    @GetMapping("/queue")
    public ApiResult<Map<String, Object>> queue(@RequestParam Map<String, String> params) {
        return ApiResult.ok(service.queue(new LinkedHashMap<String, Object>(params)));
    }

    @GetMapping("/correlation")
    public ApiResult<Map<String, Object>> correlation(@RequestParam(required = false) String keyword) {
        return ApiResult.ok(service.correlation(keyword));
    }

    @GetMapping("/rules")
    public ApiResult<Map<String, Object>> rules(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String severity,
                                                 @RequestParam(required = false) String source,
                                                 @RequestParam(required = false) String category) {
        return ApiResult.ok(service.rules(keyword, severity, source, category));
    }
}
