package com.dlp.platform.common.exception;

import com.dlp.platform.common.api.ErrorCode;

/** 租户上下文缺失或非法（400，Req 13.3）。 */
public class TenantContextException extends PlatformException {

    public TenantContextException(String message) {
        super(ErrorCode.TENANT_CONTEXT_MISSING, message);
    }
}
