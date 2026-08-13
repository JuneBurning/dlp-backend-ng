package com.dlp.platform.common.storage;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.ValidationException;

/**
 * tenantId 写入边界校验工具（Req 13.5）。在存储写入/发布前强制 tenantId 非空。
 */
public final class TenantIdValidator {

    private TenantIdValidator() {
    }

    /** 校验 tenantId 非空，否则抛 TENANT_ID_MISSING。 */
    public static void requireNonBlank(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new ValidationException(ErrorCode.TENANT_ID_MISSING, "写入/发布缺失 tenantId");
        }
    }
}
