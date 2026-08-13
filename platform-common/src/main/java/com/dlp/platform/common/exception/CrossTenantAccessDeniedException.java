package com.dlp.platform.common.exception;

import com.dlp.platform.common.api.ErrorCode;

/** 越权访问被拒绝（403，Req 13.2）。 */
public class CrossTenantAccessDeniedException extends PlatformException {

    private final String contextTenantId;
    private final String targetTenantId;
    private final String requestId;

    public CrossTenantAccessDeniedException(String contextTenantId, String targetTenantId, String requestId) {
        super(ErrorCode.CROSS_TENANT_ACCESS_DENIED,
                "越权访问被拒绝：上下文租户=" + contextTenantId + "，目标租户=" + targetTenantId);
        this.contextTenantId = contextTenantId;
        this.targetTenantId = targetTenantId;
        this.requestId = requestId;
    }

    public String getContextTenantId() {
        return contextTenantId;
    }

    public String getTargetTenantId() {
        return targetTenantId;
    }

    public String getRequestId() {
        return requestId;
    }
}
