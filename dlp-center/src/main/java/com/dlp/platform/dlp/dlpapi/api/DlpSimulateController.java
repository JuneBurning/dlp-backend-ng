package com.dlp.platform.dlp.dlpapi.api;

import com.dlp.platform.common.api.ApiResult;
import com.dlp.platform.dlp.dlpapi.service.DlpSimulateService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * DLP 策略模拟控制器（对接 apps/web-antd/src/api/dlp/simulate.ts，4 端点）。
 * 路径 /api/dlp/policies/{policyId}/simulate*；回放匹配用 PolicyRuleMatcher（Flink 抽象）。
 * （versions 端点由 DlpPolicyController 提供，两前端模块共用。）
 */
@RestController
@RequestMapping("/api/dlp/policies/{policyId}/simulate")
public class DlpSimulateController {

    private final DlpSimulateService service;

    public DlpSimulateController(DlpSimulateService service) {
        this.service = service;
    }

    @PostMapping
    public ApiResult<Map<String, Object>> start(@PathVariable String policyId,
                                                 @RequestBody(required = false) DlpSimulateApi.StartSimulationPayload payload) {
        return ApiResult.ok(service.startSimulation(policyId, payload));
    }

    @GetMapping("/{taskId}")
    public ApiResult<DlpSimulateApi.SimulationTask> progress(@PathVariable String policyId,
                                                             @PathVariable String taskId) {
        return ApiResult.ok(service.getProgress(policyId, taskId));
    }

    @GetMapping("/{taskId}/report")
    public ApiResult<DlpSimulateApi.SimulationReport> report(@PathVariable String policyId,
                                                            @PathVariable String taskId) {
        return ApiResult.ok(service.getReport(policyId, taskId));
    }

    @PostMapping("/{taskId}/publish")
    public ApiResult<Map<String, Object>> publish(@PathVariable String policyId,
                                                  @PathVariable String taskId,
                                                  @RequestBody(required = false) DlpSimulateApi.PublishPolicyPayload payload) {
        return ApiResult.ok(service.publish(policyId, taskId, payload));
    }
}
