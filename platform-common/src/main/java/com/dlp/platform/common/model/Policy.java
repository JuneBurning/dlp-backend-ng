package com.dlp.platform.common.model;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.enums.PolicyStatus;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.ValidationException;

import java.util.UUID;

/**
 * 策略。ruleSpec 为序列化后的 JSON 文本（≤1MB，Req 2.1）。
 * 维护单调递增版本号与状态（draft/published/disabled，Req 2.7）。
 */
public record Policy(
        String policyId,
        String tenantId,
        Channel channel,
        String ruleSpec,
        int version,
        PolicyStatus status
) implements java.io.Serializable {

    public Policy {
        if (policyId == null || policyId.isBlank()) {
            policyId = UUID.randomUUID().toString();
        }
        if (tenantId == null || tenantId.isBlank()) {
            throw new ValidationException(ErrorCode.TENANT_ID_MISSING, "Policy 缺失 tenantId");
        }
        if (channel == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "channel 不能为空");
        }
        if (ruleSpec == null) {
            ruleSpec = "{}";
        }
        if (version < 1) {
            version = 1;
        }
        if (status == null) {
            status = PolicyStatus.DRAFT;
        }
    }

    /** 下一版本号。 */
    public int nextVersion() {
        return version + 1;
    }
}
