package com.dlp.platform.xdr.xdrapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.xdr.xdrapi.service.XdrFrontendService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * XDR 终端安全控制器（4 端点，GET）。
 * /api/dlp/xdr/endpoint/{assets,assets/{id},process-memory,behavior}
 */
@RestController
@RequestMapping("/api/dlp/xdr/endpoint")
public class XdrEndpointController {

    private final XdrFrontendService service;

    public XdrEndpointController(XdrFrontendService service) {
        this.service = service;
    }

    @GetMapping("/assets")
    public ApiResult<Map<String, Object>> assets() {
        return ApiResult.ok(service.endpointAssets());
    }

    @GetMapping("/assets/{id}")
    public ApiResult<Map<String, Object>> hostDetail(@PathVariable String id) {
        return ApiResult.ok(service.hostDetail(id));
    }

    @GetMapping("/process-memory")
    public ApiResult<Map<String, Object>> processMemory(@RequestParam(required = false) String hostId) {
        return ApiResult.ok(service.processMemory(hostId));
    }

    @GetMapping("/behavior")
    public ApiResult<Map<String, Object>> behavior(@RequestParam(required = false) String subject) {
        return ApiResult.ok(service.behavior(subject));
    }
}
