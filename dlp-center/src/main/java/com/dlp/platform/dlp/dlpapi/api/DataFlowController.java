package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.DataFlowService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * DLP 数据流控制器（对接 apps/web-antd/src/api/dlp/data-flow.ts，5 端点）。
 * 数据流/血缘/风险路径 = GraphStore（图数据库抽象）。
 */
@RestController
@RequestMapping("/api/dlp/data-flow")
public class DataFlowController {

    private final DataFlowService service;

    public DataFlowController(DataFlowService service) {
        this.service = service;
    }

    @GetMapping("/overview")
    public ApiResult<DataFlowApi.OverviewStats> overview() {
        return ApiResult.ok(service.overview());
    }

    @GetMapping("/sankey")
    public ApiResult<DataFlowApi.SankeyResponse> sankey(
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String channel) {
        return ApiResult.ok(service.sankey(department, channel));
    }

    @GetMapping("/channels")
    public ApiResult<DataFlowApi.ChannelsResponse> channels(@RequestParam(required = false) String channel) {
        return ApiResult.ok(service.channels(channel));
    }

    @GetMapping("/risk-paths")
    public ApiResult<DataFlowApi.RiskPathsResponse> riskPaths(
            @RequestParam(required = false) String department) {
        return ApiResult.ok(service.riskPaths(department));
    }

    @GetMapping("/file-trace")
    public ApiResult<DataFlowApi.FileTraceResponse> fileTrace(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String sensitivity) {
        return ApiResult.ok(service.fileTrace(keyword, sensitivity));
    }
}
