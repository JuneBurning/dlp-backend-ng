package com.dlp.platform.dlp.dlpapi.web;

import com.dlp.platform.common.context.TenantContextFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;

/**
 * dlp-center 租户上下文过滤器：沿用 platform-common 默认（X-Tenant-Id，信网关注入），
 * 但对 SSE 流端点（endsWith "/stream"）放行——EventSource 经网关时不带 Bearer→网关注入的 X-Tenant-Id 缺失，
 * 故 dlp-center 对 /stream 放行（返回罐头进度事件，无敏感数据）。镜像网关 GatewayJwtFilter 的 /stream 放行。
 */
public class DlpTenantContextFilter extends TenantContextFilter {

    public DlpTenantContextFilter(ObjectMapper objectMapper) {
        super(objectMapper);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (super.shouldNotFilter(request)) {
            return true;
        }
        String path = request.getRequestURI();
        return path != null && path.endsWith("/stream");
    }
}
