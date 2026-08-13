package com.dlp.flink.rule;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RuleRunnerTest {

    private RuleRunner runner(List<Rule.Condition> conditions) {
        Rule r = new Rule();
        r.ruleID = "rule-1";
        r.ruleName = "测试规则";
        r.ruleMethod = "阈值规则";
        r.ruleState = "ACTIVE";
        r.riskLevel = "high";
        r.conditions = conditions;
        return new RuleRunner(r);
    }

    private Rule.Condition cond(String group, String left, String op, String right) {
        Rule.Condition c = new Rule.Condition();
        c.groupType = group;
        c.leftParameter = left;
        c.operation = op;
        c.rightParameter = right;
        return c;
    }

    @Test
    void numericEqualityMatches() {
        RuleRunner r = runner(List.of(cond("and", "dst_port", "==", "22")));
        assertThat(r.runRuleWithParameters(Map.of("dst_port", 22))).isTrue();
        assertThat(r.runRuleWithParameters(Map.of("dst_port", 80))).isFalse();
    }

    @Test
    void numericGreaterThan() {
        RuleRunner r = runner(List.of(cond("and", "count", ">", "10")));
        assertThat(r.runRuleWithParameters(Map.of("count", 50))).isTrue();
        assertThat(r.runRuleWithParameters(Map.of("count", 5))).isFalse();
    }

    @Test
    void andCombinesConditions() {
        RuleRunner r = runner(List.of(
                cond("and", "dst_port", "==", "3306"),
                cond("and", "src_ip", "==", "10.0.0.1")));
        assertThat(r.runRuleWithParameters(Map.of("dst_port", 3306, "src_ip", "10.0.0.1"))).isTrue();
        assertThat(r.runRuleWithParameters(Map.of("dst_port", 3306, "src_ip", "10.0.0.2"))).isFalse();
    }

    @Test
    void orBranchMatchesEither() {
        RuleRunner r = runner(List.of(
                cond("or", "dst_port", "==", "22"),
                cond("or", "dst_port", "==", "3306")));
        assertThat(r.runRuleWithParameters(Map.of("dst_port", 22))).isTrue();
        assertThat(r.runRuleWithParameters(Map.of("dst_port", 3306))).isTrue();
        assertThat(r.runRuleWithParameters(Map.of("dst_port", 80))).isFalse();
    }

    @Test
    void missingFieldDoesNotThrow() {
        RuleRunner r = runner(List.of(cond("and", "dst_port", "==", "22")));
        assertThat(r.runRuleWithParameters(Map.of())).isFalse();
    }

    @Test
    void riskScoreFromLevel() {
        RuleRunner r = runner(List.of(cond("and", "x", "==", "1")));
        r.rule().riskLevel = "critical";
        assertThat(r.riskScore()).isEqualTo(90);
    }
}
