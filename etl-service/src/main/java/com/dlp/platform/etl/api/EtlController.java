package com.dlp.platform.etl.api;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.etl.handler.EtlHandler;
import com.dlp.platform.etl.repository.EtlRunStore;
import com.dlp.platform.etl.repository.SourceConfigStore;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ETL 域 REST 接口（仿 compliance {@code ReportController}）。
 * 网关路由 /api/dlp/etl/* → etl-service:8095（见 GatewayRouteRegistry）。
 * - POST   /api/dlp/etl/ingest       手动推送原始报文（HTTP 源路径）
 * - GET    /api/dlp/etl/sources       当前租户源配置列表
 * - POST   /api/dlp/etl/sources       注册/更新源配置
 * - GET    /api/dlp/etl/runs          运行历史（分页）
 * - GET    /api/dlp/etl/stats         计数快照
 */
@RestController
@RequestMapping("/api/dlp/etl")
public class EtlController {

    private final EtlHandler handler;
    private final SourceConfigStore sourceStore;
    private final EtlRunStore runStore;

    public EtlController(EtlHandler handler, SourceConfigStore sourceStore, EtlRunStore runStore) {
        this.handler = handler;
        this.sourceStore = sourceStore;
        this.runStore = runStore;
    }

    @PostMapping("/ingest")
    public ApiResult<Map<String, Object>> ingest(@RequestHeader(ApiConstants.HEADER_TENANT_ID) String tenantId,
                                                 @RequestBody String raw,
                                                 @RequestParam(defaultValue = "HTTP") String sourceType) {
        handler.ingest(raw, sourceType, tenantId);
        return ApiResult.ok(Map.of("accepted", true));
    }

    @GetMapping("/sources")
    public ApiResult<Map<String, Object>> sources(@RequestHeader(ApiConstants.HEADER_TENANT_ID) String tenantId) {
        List<SourceConfigStore.SourceConfig> items = sourceStore.forTenant(tenantId);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", items);
        r.put("total", items.size());
        return ApiResult.ok(r);
    }

    @PostMapping("/sources")
    public ApiResult<SourceConfigStore.SourceConfig> register(@RequestHeader(ApiConstants.HEADER_TENANT_ID) String tenantId,
                                                              @Valid @RequestBody EtlApi.SourceConfigRequest req) {
        SourceConfigStore.SourceConfig cfg = new SourceConfigStore.SourceConfig(
                tenantId,
                req.sourceType(),
                req.enabled() == null ? true : req.enabled(),
                req.pollIntervalMs(),
                req.connectionParams()
        );
        sourceStore.register(cfg);
        return ApiResult.ok(cfg);
    }

    @GetMapping("/runs")
    public ApiResult<Map<String, Object>> runs(@RequestHeader(ApiConstants.HEADER_TENANT_ID) String tenantId,
                                               @RequestParam(required = false) Integer page,
                                               @RequestParam(required = false) Integer pageSize) {
        return ApiResult.ok(runStore.forTenant(tenantId, page, pageSize));
    }

    @GetMapping("/stats")
    public ApiResult<Map<String, Object>> stats() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("handler", handler.stats());
        r.put("runs", runStore.stats());
        return ApiResult.ok(r);
    }
}
