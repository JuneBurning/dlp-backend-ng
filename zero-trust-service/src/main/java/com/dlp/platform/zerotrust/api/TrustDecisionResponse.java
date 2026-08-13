package com.dlp.platform.zerotrust.api;

import com.dlp.platform.common.enums.TrustDecision;

import java.time.Instant;

/** 信任决策（Req 7.1）：放行/拒绝/二次验证。 */
public record TrustDecisionResponse(String subject, String resource, TrustDecision decision, Instant timestamp) {

    public TrustDecisionResponse {
        if (timestamp == null) {
            timestamp = Instant.now();
        }
    }
}
