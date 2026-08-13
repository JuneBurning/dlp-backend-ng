package com.dlp.platform.common.context;

import java.util.Objects;

/**
 * 租户上下文。贯穿单次请求全链路，携带 tenantId 与 requestId。
 * 对应设计文档"多租户隔离键 tenantId 贯穿全链路"与 Req 13。
 */
public final class TenantContext {

    private final String tenantId;
    private final String requestId;

    public TenantContext(String tenantId, String requestId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException("tenantId 不能为空");
        }
        this.tenantId = tenantId;
        this.requestId = requestId;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getRequestId() {
        return requestId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TenantContext that)) return false;
        return Objects.equals(tenantId, that.tenantId) && Objects.equals(requestId, that.requestId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, requestId);
    }

    @Override
    public String toString() {
        return "TenantContext{tenantId='" + tenantId + "', requestId='" + requestId + "'}";
    }
}
