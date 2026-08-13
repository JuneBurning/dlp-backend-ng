package com.dlp.platform.zerotrust.api;

import com.dlp.platform.zerotrust.domain.Segment;
import com.dlp.platform.zerotrust.service.ZeroTrustService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 零信任 REST 接口。
 * - POST /api/zt/evaluate   持续信任评估（Req 7.1/7.2）
 * - POST /api/zt/enforce    策略执行（Req 7.3/7.4）
 * - GET  /api/zt/segments   微隔离网段列表（Req 7.5）
 */
@RestController
@RequestMapping("/api/zt")
public class ZeroTrustController {

    private final ZeroTrustService service;

    public ZeroTrustController(ZeroTrustService service) {
        this.service = service;
    }

    @PostMapping("/evaluate")
    public TrustDecisionResponse evaluate(@Valid @RequestBody EvaluateRequest request) {
        return service.evaluateTrust(request);
    }

    @PostMapping("/enforce")
    public EnforcementAck enforce(@Valid @RequestBody EnforceRequest request) {
        return service.enforcePolicy(request);
    }

    @GetMapping("/segments")
    public List<Segment> segments() {
        return service.listSegments();
    }
}
