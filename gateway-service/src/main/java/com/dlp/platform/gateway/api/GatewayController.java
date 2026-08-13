package com.dlp.platform.gateway.api;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.RateLimitException;
import com.dlp.platform.gateway.forward.ForwardRequest;
import com.dlp.platform.gateway.forward.ForwardResponse;
import com.dlp.platform.gateway.forward.Forwarder;
import com.dlp.platform.gateway.ratelimit.GatewayRateLimiter;
import com.dlp.platform.gateway.routing.GatewayRouteRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 网关代理控制器。/api/** 统一入口：路由解析（16 服务域）+ 租户上下文 + Redis 分布式限流 + 转发。
 * 响应头按多值全部回写（如多个 Set-Cookie）。
 */
@RestController
public class GatewayController {

    private final GatewayRouteRegistry routes;
    private final GatewayRateLimiter rateLimiter;
    private final Forwarder forwarder;

    public GatewayController(GatewayRouteRegistry routes, GatewayRateLimiter rateLimiter, Forwarder forwarder) {
        this.routes = routes;
        this.rateLimiter = rateLimiter;
        this.forwarder = forwarder;
    }

    @RequestMapping("/api/**")
    public ResponseEntity<byte[]> proxy(HttpServletRequest request) throws IOException {
        String path = request.getRequestURI();
        String query = request.getQueryString();
        String fullPath = query == null ? path : path + "?" + query;
        GatewayRouteRegistry.Route route = routes.resolve(path)
                .orElseThrow(() -> new NotFoundException("无匹配路由：" + path));

        // 租户上下文（公共路径如 /api/auth/login、SSE 流时为 null，放行不要求）
        TenantContext ctx = TenantContextHolder.get();
        String tenantId = ctx == null ? null : ctx.getTenantId();

        // Redis 分布式限流（多副本共享配额）；无租户上下文的公共路径按 null 跳过
        if (tenantId != null) {
            long retry = rateLimiter.tryAcquire(tenantId);
            if (retry > 0) {
                throw new RateLimitException(retry);
            }
        }

        byte[] body = request.getInputStream().readAllBytes();
        Map<String, String> headers = copyHeaders(request, tenantId);

        ForwardResponse resp = forwarder.forward(new ForwardRequest(
                route.serviceName(), route.port(), fullPath, request.getMethod(), headers, body));

        // 多值响应头全部回写
        HttpHeaders respHeaders = new HttpHeaders();
        if (resp.headers() != null) {
            resp.headers().forEach(respHeaders::addAll);
        }
        return ResponseEntity.status(resp.status())
                .headers(respHeaders)
                .body(resp.body());
    }

    private static Map<String, String> copyHeaders(HttpServletRequest request, String tenantId) {
        Map<String, String> headers = new HashMap<>();
        Enumeration<String> names = request.getHeaderNames();
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            headers.put(name, request.getHeader(name));
        }
        // 公共路径（登录/SSE 流）无 JWT 上下文 → 注入默认租户供下游 X-Tenant-Id 过滤器放行
        headers.put(ApiConstants.HEADER_TENANT_ID, tenantId != null ? tenantId : "t-default");
        return headers;
    }
}
