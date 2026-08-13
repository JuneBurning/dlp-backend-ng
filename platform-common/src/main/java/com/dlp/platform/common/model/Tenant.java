package com.dlp.platform.common.model;

import com.dlp.platform.common.enums.IsolationMode;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.ValidationException;

import java.util.UUID;

/**
 * 租户。tenantId 为 RLS 隔离键，贯穿全链路（Req 13.4）。
 * dataRetentionDays ∈ [1,3650]（Req 16.1）。
 */
public record Tenant(
        String tenantId,
        String name,
        int dataRetentionDays,
        int hotTierDays,
        int warmTierDays,
        IsolationMode isolationMode
) {

    public Tenant {
        if (tenantId == null || tenantId.isBlank()) {
            tenantId = UUID.randomUUID().toString();
        }
        if (name == null || name.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "租户名称不能为空");
        }
        if (dataRetentionDays < 1 || dataRetentionDays > 3650) {
            throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE,
                    "dataRetentionDays 必须在 1-3650 之间，实际：" + dataRetentionDays);
        }
        if (isolationMode == null) {
            isolationMode = IsolationMode.LOGICAL;
        }
    }
}
