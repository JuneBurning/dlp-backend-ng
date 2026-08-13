package com.dlp.platform.policy.api;

import com.dlp.platform.common.model.Policy;
import com.dlp.platform.policy.domain.SimulationResult;
import com.dlp.platform.policy.service.PolicyService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 策略引擎 REST 接口。
 * - POST /api/policies                      创建策略（Req 2.1/2.2）
 * - POST /api/policies/{id}/simulate        模拟测试（Req 2.3）
 * - POST /api/policies/{id}/publish         发布策略（Req 2.4/2.5）
 * - GET  /api/policies/{id}                  查询策略
 */
@RestController
@RequestMapping("/api/policies")
public class PolicyController {

    private final PolicyService service;

    public PolicyController(PolicyService service) {
        this.service = service;
    }

    @PostMapping
    public Policy create(@Valid @RequestBody CreatePolicyRequest request) {
        return service.createPolicy(request);
    }

    @PostMapping("/{policyId}/simulate")
    public SimulationResult simulate(@PathVariable String policyId, @Valid @RequestBody SimulateRequest request) {
        return service.simulate(policyId, request);
    }

    @PostMapping("/{policyId}/publish")
    public PublishAck publish(@PathVariable String policyId) {
        return service.publishPolicy(policyId);
    }

    @GetMapping("/{policyId}")
    public Policy get(@PathVariable String policyId) {
        return service.getPolicy(policyId);
    }
}
