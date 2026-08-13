package com.dlp.platform.gateway.routing;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * 网关路由表（Task 24.1）。将 12 个服务域路径前缀映射到后端服务名+端口。
 */
@Component
public class GatewayRouteRegistry {

    public record Route(String prefix, String serviceName, int port) {
    }

    private final List<Route> routes = List.of(
            // 合并运行时：ingest + agents 由 dlp-center(8085) 单 JVM 承载（共享 InMemoryEventBus）
            new Route("/api/agents", "dlp-center", 8085),
            new Route("/api/ingest", "dlp-center", 8085),
            // platform-service 管理域：auth/user/menu（无 dlp 前缀，独立路由）
            new Route("/api/auth", "platform-service", 8093),
            new Route("/api/user", "platform-service", 8093),
            new Route("/api/menu", "platform-service", 8093),
            new Route("/api/policies", "policy-service", 8082),
            new Route("/api/audit", "audit-service", 8084),
            // /api/dlp 下的管理域子路径 → platform-service（必须排在 /api/dlp 通配之前，first-match）
            new Route("/api/dlp/users", "platform-service", 8093),
            new Route("/api/dlp/roles", "platform-service", 8093),
            // /api/dlp/platform/agents → dlp-center（Agent fleet，读 AgentRegistry）；须排在 /api/dlp/platform 之前
            new Route("/api/dlp/platform/agents", "dlp-center", 8085),
            new Route("/api/dlp/platform", "platform-service", 8093),
            new Route("/api/dlp/audit-logs", "platform-service", 8093),
            // /api/dlp/xdr → xdr-service（必须排在 /api/dlp 通配之前，first-match）
            new Route("/api/dlp/xdr", "xdr-service", 8086),
            // /api/dlp/reports → compliance-service（design.md §3.11 报表域归 compliance；须排在 /api/dlp 通配之前）
            // 但 /api/dlp/reports/sla-stats → dlp-center（SLA 是 alert 域聚合，需 dlp_alerts；更具体前缀 first-match）
            new Route("/api/dlp/reports/sla-stats", "dlp-center", 8085),
            new Route("/api/dlp/reports", "compliance-service", 8092),
            // /api/dlp/etl → etl-service（多源外部数据接入；须排在 /api/dlp 通配之前，first-match）
            new Route("/api/dlp/etl", "etl-service", 8095),
            new Route("/api/dlp", "dlp-center", 8085),
            new Route("/api/xdr", "xdr-service", 8086),
            new Route("/api/ueba", "ueba-service", 8087),
            new Route("/api/zt", "zero-trust-service", 8088),
            new Route("/api/soar", "soar-service", 8089),
            new Route("/api/investigation", "investigation-service", 8090),
            new Route("/api/aidr", "aidr-service", 8091),
            new Route("/api/compliance", "compliance-service", 8092),
            new Route("/api/platform", "platform-service", 8093)
    );

    /** 按路径前缀解析后端路由。 */
    public Optional<Route> resolve(String path) {
        if (path == null) {
            return Optional.empty();
        }
        return routes.stream().filter(r -> path.startsWith(r.prefix())).findFirst();
    }

    public List<Route> all() {
        return routes;
    }
}
