package com.dlp.platform.policy.domain;

/** 单条样本事件的模拟命中结果。 */
public record SimulationHit(String eventId, int index, boolean hit) {
}
