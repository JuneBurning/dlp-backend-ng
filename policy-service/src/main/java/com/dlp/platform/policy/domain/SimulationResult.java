package com.dlp.platform.policy.domain;

import java.util.List;

/**
 * 策略模拟结果（Req 2.3）。包含样本总数、命中数与逐条命中明细。
 */
public record SimulationResult(
        String policyId,
        int version,
        int totalSamples,
        int hitCount,
        List<SimulationHit> hits
) {
    public SimulationResult {
        hits = hits == null ? List.of() : List.copyOf(hits);
    }
}
