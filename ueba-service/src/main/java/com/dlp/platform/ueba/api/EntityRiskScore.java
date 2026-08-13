package com.dlp.platform.ueba.api;

/** 实体风险评分（Req 6.5），取值 0-100。 */
public record EntityRiskScore(String entityId, double score) {
}
