package com.dlp.platform.ingest.api;

import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Agent 管理 REST 接口（读路径）。
 * - GET /api/agents        列出租户内全部已接入 Agent（供 DLP Agent 管理页/接入组织 boundTerminals/dlp-center 扫描 targeting/验证）
 * - GET /api/agents/{id}   单个 Agent 摘要
 *
 * 写路径（register/heartbeat/ingest）在 {@link IngestController}。tenantId 取自 X-Tenant-Id（网关注入）。
 */
@RestController
@RequestMapping("/api/agents")
public class AgentController {

    private final AgentRegistry registry;

    public AgentController(AgentRegistry registry) {
        this.registry = registry;
    }

    @GetMapping
    public List<AgentSummary> list() {
        return registry.list(currentTenant());
    }

    @GetMapping("/{id}")
    public AgentSummary detail(@PathVariable String id) {
        return registry.findById(id).orElse(null);
    }

    private String currentTenant() {
        var ctx = TenantContextHolder.get();
        return ctx == null ? "t-default" : ctx.getTenantId();
    }
}
