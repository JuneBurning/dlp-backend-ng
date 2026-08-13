package com.dlp.platform.ingest.api;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.ingest.domain.AgentConfig;
import com.dlp.platform.ingest.domain.AgentInfo;
import com.dlp.platform.ingest.domain.AgentToken;
import com.dlp.platform.ingest.domain.IngestAck;
import com.dlp.platform.ingest.service.IngestService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 摄取网关 REST 接口。
 * - POST /api/agents/register  Agent 注册（Req 1.5/1.6）
 * - POST /api/agents/heartbeat Agent 心跳（Req 1.7）
 * - POST /api/ingest/batches   批次摄取（Req 1.1–1.4），受租户限流（Req 1.8）
 */
@RestController
@RequestMapping("/api")
public class IngestController {

    private final IngestService service;

    public IngestController(IngestService service) {
        this.service = service;
    }

    @PostMapping("/agents/register")
    public AgentToken register(@Valid @RequestBody AgentInfo info) {
        return service.registerAgent(info);
    }

    @PostMapping("/agents/heartbeat")
    public AgentConfig heartbeat(@RequestHeader(ApiConstants.HEADER_AGENT_TOKEN) String token) {
        return service.heartbeat(token);
    }

    @PostMapping("/ingest/batches")
    public IngestAck ingestBatch(@RequestHeader(ApiConstants.HEADER_AGENT_TOKEN) String token,
                                 @Valid @RequestBody IngestBatchRequest request) {
        return service.ingestBatch(token, request);
    }
}
