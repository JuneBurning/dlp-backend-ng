package com.dlp.platform.policy.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 策略服务配置。
 * - maxRuleSpecBytes: ruleSpec 序列化后最大字节数（≤1MB，Req 2.1/2.2）
 * - maxSampleEvents: 模拟测试最大样本事件数（≤10000，Req 2.3）
 * - simulateTimeoutSeconds: 模拟回放超时（30s，Req 2.3）
 */
@ConfigurationProperties(prefix = "dlp.policy")
public record PolicyProperties(
        int maxRuleSpecBytes,
        int maxSampleEvents,
        int simulateTimeoutSeconds
) {
}
