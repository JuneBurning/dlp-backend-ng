package com.dlp.flink.rule;

import com.googlecode.aviator.Expression;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Serializable;
import java.util.Map;

/**
 * 规则执行器（移植自 secbrain {@code RuleRunner}）。
 *
 * <p>持有预编译的 Aviator {@link Expression}；{@link #runRuleWithParameters(Map)} 对事件字段 map 求值。
 * 仅实现非聚合阈值/白/黑名单规则（源码聚合分支由 4 类 CEP 检测器承担，此处理为单事件判定）。
 */
public class RuleRunner implements Serializable {

    private static final Logger log = LoggerFactory.getLogger(RuleRunner.class);

    private final Rule rule;
    private final Expression expression;

    public RuleRunner(Rule rule) {
        this.rule = rule;
        this.expression = RuleParser.compile(rule);
    }

    public Rule rule() {
        return rule;
    }

    public String ruleId() {
        return rule.ruleID;
    }

    /** 对事件字段 map 求值规则条件。异常降级为不命中（不阻断流）。 */
    public boolean runRuleWithParameters(Map<String, Object> params) {
        try {
            Object result = expression.execute(params);
            return Boolean.TRUE.equals(result);
        } catch (Exception e) {
            log.debug("规则 {} 求值失败（按未命中处理）: {}", rule.ruleID, e.getMessage());
            return false;
        }
    }

    /** 风险等级 → 0-100 数值（用于 Alert.riskScore）。 */
    public double riskScore() {
        if (rule.riskLevel == null) {
            return 50;
        }
        return switch (rule.riskLevel.toLowerCase()) {
            case "critical", "严重" -> 90;
            case "high", "高" -> 70;
            case "low", "低" -> 30;
            default -> 50;
        };
    }
}
