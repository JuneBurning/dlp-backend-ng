package com.dlp.platform.platformmgmt.auth.web;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextFilter;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.auth.JwtTokenService;
import com.dlp.platform.common.auth.AuthProperties;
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
 * 鉴权 + 租户上下文合一过滤器（仅 platform-service）。
 * 以 @Bean TenantContextFilter 注册，覆盖 platform-common 默认实现（@ConditionalOnMissingBean）。
 *
 * 行为：
 * - 公共路径（dlp.auth.public-paths + /actuator,/health,/error）放行，不要求 token。
 * - 其余路径要求 Authorization: Bearer <accessToken>；解析后注入 TenantContext + CurrentUser。
 * - 无/失效 token → 401 信封 {code:-1,data:null,message} 触发前端 refresh/重登。
 */
public class AuthTenantContextFilter extends TenantContextFilter {

    private static final String BEARER = "Bearer ";

    private final JwtTokenService jwt;
    private final AuthProperties props;

    public AuthTenantContextFilter(com.fasterxml.jackson.databind.ObjectMapper objectMapper,
                                   JwtTokenService jwt, AuthProperties props) {
        super(objectMapper);
        this.jwt = jwt;
        this.props = props;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (super.shouldNotFilter(request)) {
            return true;
        }
        String path = request.getRequestURI();
        for (String p : props.publicPaths()) {
            if (path.startsWith(p)) {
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
        String userId = (String) claims.get("userId");
        String username = (String) claims.get("username");
        List<String> roles = JwtTokenService.extractRoles(claims);
        if (tenantId == null || tenantId.isBlank() || userId == null) {
            writeUnauthorized(response, "未授权：令牌缺少租户/用户信息");
            return;
        }

        TenantContextHolder.set(new TenantContext(tenantId, requestId));
        CurrentUserHolder.set(new CurrentUser(userId, tenantId, username, roles));
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
            CurrentUserHolder.clear();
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
