package com.dlp.flink.rule;

import com.dlp.platform.common.model.Policy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.flink.api.common.functions.MapFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Policy → RuleRunner 转换（移植自 secbrain {@code RuleToRuleRunnerFunction}）。
 *
 * <p>解析 {@link Policy#ruleSpec()}（JSON）为 {@link Rule}。仅当 ruleSpec 含 {@code conditions}
 * （高级 schema）时才生成 RuleRunner；否则返回 null（交由平台 keyword 匹配器处理，避免误命中）。
 */
public class PolicyToRuleRunner implements MapFunction<Policy, RuleRunner> {

    private static final Logger log = LoggerFactory.getLogger(PolicyToRuleRunner.class);
    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public RuleRunner map(Policy policy) {
        if (policy == null || policy.ruleSpec() == null || policy.ruleSpec().isBlank()) {
            return null;
        }
        try {
            Rule rule = mapper.readValue(policy.ruleSpec(), Rule.class);
            rule.ruleID = policy.policyId();
            rule.tenantId = policy.tenantId();
            rule.channel = policy.channel() == null ? null : policy.channel().getCode();
            rule.ruleState = "ACTIVE";
            if (rule.conditions == null || rule.conditions.isEmpty()) {
                return null; // 非高级 schema，跳过
            }
            return new RuleRunner(rule);
        } catch (Exception e) {
            log.warn("Policy {} ruleSpec 解析失败（跳过）: {}", policy.policyId(), e.getMessage());
            return null;
        }
    }
}
