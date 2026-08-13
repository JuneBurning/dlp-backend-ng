package com.dlp.platform.aidr.usage;

/** AIDR 用量统计聚合结果（对齐前端 access-logs/ai-apps 的统计卡）。 */
public record UsageStats(long total, long blocked, long highRisk, long distinctUsers) {
}
