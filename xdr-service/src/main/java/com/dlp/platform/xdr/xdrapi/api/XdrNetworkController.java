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
 * XDR 网络检测控制器（3 端点，GET）。
 * /api/dlp/xdr/network/{traffic,ids,sandbox}
 */
@RestController
@RequestMapping("/api/dlp/xdr/network")
public class XdrNetworkController {

    private final XdrFrontendService service;

    public XdrNetworkController(XdrFrontendService service) {
        this.service = service;
    }

    @GetMapping("/traffic")
    public ApiResult<Map<String, Object>> traffic(@RequestParam Map<String, String> params) {
        return ApiResult.ok(service.networkTraffic(new LinkedHashMap<String, Object>(params)));
    }

    @GetMapping("/ids")
    public ApiResult<Map<String, Object>> ids(@RequestParam Map<String, String> params) {
        return ApiResult.ok(service.ids(new LinkedHashMap<String, Object>(params)));
    }

    @GetMapping("/sandbox")
    public ApiResult<Map<String, Object>> sandbox() {
        return ApiResult.ok(service.sandbox());
    }
}
