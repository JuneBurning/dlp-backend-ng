package com.dlp.platform.zerotrust.api;

import com.dlp.platform.common.enums.TrustDecision;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** 策略执行请求（Req 7.3/7.4）。 */
public record EnforceRequest(
        @NotBlank String sessionId,
        @NotNull TrustDecision decision
) {
}
