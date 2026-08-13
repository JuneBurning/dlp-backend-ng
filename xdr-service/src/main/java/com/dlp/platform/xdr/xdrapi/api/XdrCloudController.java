package com.dlp.platform.xdr.xdrapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.xdr.xdrapi.service.XdrFrontendService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * XDR 云工作负载控制器（3 端点，GET）。
 * /api/dlp/xdr/cloud/{container,discovery,serverless}
 */
@RestController
@RequestMapping("/api/dlp/xdr/cloud")
public class XdrCloudController {

    private final XdrFrontendService service;

    public XdrCloudController(XdrFrontendService service) {
        this.service = service;
    }

    @GetMapping("/container")
    public ApiResult<Map<String, Object>> container() {
        return ApiResult.ok(service.cloudContainer());
    }

    @GetMapping("/discovery")
    public ApiResult<Map<String, Object>> discovery() {
        return ApiResult.ok(service.cloudDiscovery());
    }

    @GetMapping("/serverless")
    public ApiResult<Map<String, Object>> serverless() {
        return ApiResult.ok(service.cloudServerless());
    }
}
