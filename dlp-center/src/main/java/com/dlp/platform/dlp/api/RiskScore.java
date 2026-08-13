package com.dlp.platform.dlp.api;

/** 风险评分（Req 4.8），取值 0-100（含边界）。 */
public record RiskScore(String eventId, double score) {
}
