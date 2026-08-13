package com.dlp.platform.common.context;

import com.dlp.platform.common.api.ApiConstants;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.api.ErrorResponse;
import com.dlp.platform.common.exception.TenantContextException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 租户上下文过滤器。
 * 从请求头 X-Tenant-Id 提取并校验 tenantId；缺失或格式非法时拒绝并返回 400 ErrorResponse（Req 13.3）。
 * 放行 actuator/健康检查路径。
 */
public class TenantContextFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TenantContextFilter.class);

    /** tenantId 合法格式：字母数字开头，允许 . _ -，长度 1-128。 */
    private static final Pattern TENANT_ID_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$");

    private static final String[] SKIP_PATHS = {"/actuator", "/health", "/error"};

    private final ObjectMapper objectMapper;

    public TenantContextFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        for (String skip : SKIP_PATHS) {
            if (path.startsWith(skip)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String tenantId = request.getHeader(ApiConstants.HEADER_TENANT_ID);
        String requestId = request.getHeader(ApiConstants.HEADER_REQUEST_ID);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }

        if (tenantId == null || tenantId.isBlank()) {
            writeError(response, ErrorCode.TENANT_CONTEXT_MISSING, "租户上下文缺失：请求头 " + ApiConstants.HEADER_TENANT_ID + " 不能为空", requestId);
            return;
        }
        if (!TENANT_ID_PATTERN.matcher(tenantId).matches()) {
            writeError(response, ErrorCode.TENANT_CONTEXT_MISSING, "租户上下文非法：tenantId 格式不合规", requestId);
            return;
        }

        TenantContext context = new TenantContext(tenantId, requestId);
        TenantContextHolder.set(context);
        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void writeError(HttpServletResponse response, ErrorCode code, String message, String traceId) throws IOException {
        response.setStatus(code.statusCode());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        ErrorResponse body = ErrorResponse.of(code, message, traceId);
        try {
            response.getWriter().write(objectMapper.writeValueAsString(body));
        } catch (IOException e) {
            log.error("写入租户上下文错误响应失败", e);
        }
    }
}
