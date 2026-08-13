package com.dlp.platform.gateway.auth;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextFilter;
import com.dlp.platform.common.context.TenantContextHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 网关 JWT 鉴权 + 租户上下文过滤器（仅 gateway-service）。
 * 以 @Bean TenantContextFilter 注册（GatewayAuthConfig），覆盖 platform-common 默认的 X-Tenant-Id 过滤器。
 *
 * <p>行为：
 * <ul>
 *   <li>公共路径（dlp.auth.public-paths + SSE endsWith("/stream")）放行，不要求 token（无 TenantContext）。</li>
 *   <li>其余路径要求 Authorization: Bearer &lt;accessToken&gt;；校验后注入 TenantContext(tenantId)。
 *       GatewayController 据此注入 X-Tenant-Id 头转发给下游服务域（dlp-center 信此头）。</li>
 *   <li>无/失效 token → 401 vben 信封 {code:-1,data:null,message} 触发前端 refresh/重登。</li>
 * </ul>
 * 注意：用 platform-service 同密钥签发/校验，故 platform-service 签发的 JWT 在此被认可。
 */
public class GatewayJwtFilter extends TenantContextFilter {

    private static final String BEARER = "Bearer ";

    private final JwtTokenService jwt;
    private final List<String> publicPaths;

    public GatewayJwtFilter(ObjectMapper objectMapper, JwtTokenService jwt, List<String> publicPaths) {
        super(objectMapper);
        this.jwt = jwt;
        this.publicPaths = publicPaths == null ? List.of() : List.copyOf(publicPaths);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (super.shouldNotFilter(request)) {
            return true;
        }
        // CORS 预检（OPTIONS）放行，交由 Spring CORS 处理
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        if (path != null && path.endsWith("/stream")) {
            return true;   // SSE 流：EventSource 无法带 Bearer，放行（下游返回罐头进度，无敏感数据）
        }
        for (String p : publicPaths) {
            if (path != null && path.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String requestId = request.getHeader(ApiConstants.HEADER_REQUEST_ID);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }

        String auth = request.getHeader("Authorization");
        if (auth == null || !auth.startsWith(BEARER)) {
            writeUnauthorized(response, "未授权：缺少 Bearer token");
            return;
        }

        String token = auth.substring(BEARER.length()).trim();
        Map<String, Object> claims;
        try {
            claims = jwt.parseAccessToken(token);
        } catch (Exception e) {
            writeUnauthorized(response, "未授权或令牌已失效：" + e.getMessage());
            return;
        }

        String tenantId = (String) claims.get("tenantId");
        if (tenantId == null || tenantId.isBlank()) {
            writeUnauthorized(response, "未授权：令牌缺少租户信息");
            return;
        }

        TenantContextHolder.set(new TenantContext(tenantId, requestId));
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        // vben 信封：{code:-1, data:null, message}
        String body = "{\"code\":-1,\"data\":null,\"message\":\""
                + message.replace("\"", "\\\"") + "\"}";
        response.getWriter().write(body);
    }
}
