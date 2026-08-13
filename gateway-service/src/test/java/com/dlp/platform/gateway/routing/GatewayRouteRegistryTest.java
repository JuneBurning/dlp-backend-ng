package com.dlp.platform.gateway.routing;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关路由表测试。
 */
class GatewayRouteRegistryTest {

    private final GatewayRouteRegistry registry = new GatewayRouteRegistry();

    @Test
    void resolveByPrefix() {
        // 合并运行时：ingest + agents 由 dlp-center(8085) 单 JVM 承载
        assertThat(registry.resolve("/api/ingest/batches"))
                .hasValueSatisfying(r -> {
                    assertThat(r.serviceName()).isEqualTo("dlp-center");
                    assertThat(r.port()).isEqualTo(8085);
                });
        assertThat(registry.resolve("/api/agents"))
                .hasValueSatisfying(r -> assertThat(r.serviceName()).isEqualTo("dlp-center"));
        // /api/dlp/events/query 命中 /api/dlp 通配 → dlp-center（非 platform-service）
        assertThat(registry.resolve("/api/dlp/events/query"))
                .hasValueSatisfying(r -> assertThat(r.serviceName()).isEqualTo("dlp-center"));
    }

    @Test
    void dlpManagementSubpaths_routeToPlatformService() {
        // 更具体前缀 first-match：/api/dlp/users|roles|platform|audit-logs → platform-service(8093)
        assertThat(registry.resolve("/api/dlp/users")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName)
                .isEqualTo("platform-service");
        assertThat(registry.resolve("/api/dlp/roles")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName)
                .isEqualTo("platform-service");
        assertThat(registry.resolve("/api/dlp/platform/tenants")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName)
                .isEqualTo("platform-service");
        // /api/dlp/platform/agents → dlp-center（Agent fleet，更具体前缀 first-match，排在 /api/dlp/platform 之前）
        assertThat(registry.resolve("/api/dlp/platform/agents/dlp-agent")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName)
                .isEqualTo("dlp-center");
        assertThat(registry.resolve("/api/dlp/audit-logs")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName)
                .isEqualTo("platform-service");
        // /api/dlp/xdr → xdr-service(8086)，更具体前缀 first-match
        assertThat(registry.resolve("/api/dlp/xdr/alerts/realtime")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName)
                .isEqualTo("xdr-service");
        // /api/dlp/reports → compliance-service(8092)，design §3.11 报表域归 compliance，更具体前缀 first-match
        assertThat(registry.resolve("/api/dlp/reports/templates")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName)
                .isEqualTo("compliance-service");
        // /api/dlp/reports/sla-stats → dlp-center（SLA 是 alert 域，需 dlp_alerts；更具体前缀 first-match 排在 reports 之前）
        assertThat(registry.resolve("/api/dlp/reports/sla-stats")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName)
                .isEqualTo("dlp-center");
        // 其余 /api/dlp/* → dlp-center
        assertThat(registry.resolve("/api/dlp/policies")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName)
                .isEqualTo("dlp-center");
    }

    @Test
    void authUserMenu_routeToPlatformService() {
        assertThat(registry.resolve("/api/auth/login")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName).isEqualTo("platform-service");
        assertThat(registry.resolve("/api/user/info")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName).isEqualTo("platform-service");
        assertThat(registry.resolve("/api/menu/all")).get()
                .extracting(GatewayRouteRegistry.Route::serviceName).isEqualTo("platform-service");
    }

    @Test
    void unknownRoute_empty() {
        assertThat(registry.resolve("/unknown/path")).isEmpty();
        assertThat(registry.resolve(null)).isEmpty();
    }

    @Test
    void allRoutesCover() {
        // 12 域 + 3 (auth/user/menu) + 4 (dlp/users|roles|platform|audit-logs) + 3 (dlp/xdr|dlp/reports|dlp/reports/sla-stats)
        // + 2 (合并运行时新增: agents + dlp/platform/agents) + 1 (dlp/etl → etl-service:8095) = 25
        assertThat(registry.all()).hasSize(25);
    }
}
