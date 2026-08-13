package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.EvidenceCenterService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 证据中心控制器（对接 apps/web-antd/src/api/dlp/evidence-center.ts，3 端点）。
 * 证据元数据 = JPA（PostgreSQL），证据对象本体预留 ObjectStore(MinIO) 的 object_key。
 */
@RestController
@RequestMapping("/api/dlp/evidence-center")
public class EvidenceCenterController {

    private final EvidenceCenterService service;

    public EvidenceCenterController(EvidenceCenterService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResult<EvidenceCenterApi.EvidenceCenterListResponse> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String preservationStatus,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(service.list(keyword, type, source, severity, preservationStatus, page, pageSize));
    }

    @GetMapping("/{id}")
    public ApiResult<EvidenceCenterApi.EvidenceCenterDetail> detail(@PathVariable String id) {
        return ApiResult.ok(service.detail(id));
    }

    @PostMapping("/batch")
    public ApiResult<EvidenceCenterApi.EvidenceCenterBatchResult> batch(
            @RequestBody EvidenceCenterApi.EvidenceCenterBatchPayload payload) {
        return ApiResult.ok(service.batch(payload));
    }
}
