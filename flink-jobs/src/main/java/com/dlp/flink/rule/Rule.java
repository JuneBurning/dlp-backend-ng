package com.dlp.flink.rule;

import java.io.Serializable;
import java.util.List;

/**
 * 规则模型（移植自 secbrain {@code Rule}，简化子集）。
 *
 * <p>对应 platform {@code Policy.ruleSpec} 的高级 schema（含 conditions 数组）。
 * 由 {@link RuleParser} 解析、{@link RuleRunner} 执行。
 */
public class Rule implements Serializable {

    public String ruleID;
    public String ruleName;
    /** "阈值规则" / "白名单规则" / "黑名单规则" / "情报规则" */
    public String ruleMethod;
    /** "ACTIVE" / "INACTIVE" */
    public String ruleState;
    public String riskLevel;
    public String suggestion;
    public String ruleType;
    /** 租户（来自 Policy.tenantId）。 */
    public String tenantId;
    /** 通道码（来自 Policy.channel）。 */
    public String channel;
    public List<Condition> conditions;
    public List<String> filterList;
    public String filterListFieldName;

    /** 单条件（Aviator 表达式片段）。 */
    public static class Condition implements Serializable {
        public String groupType;   // and/or → &&/||
        public String leftParameter;
        public String operation;   // contains/equals/==/!=/</>/<=/>= is_empty =~
        public String rightParameter;
    }

    public Rule() {
    }

    public String getRuleID() { return ruleID; }
    public String getRuleName() { return ruleName; }
    public String getRuleMethod() { return ruleMethod; }
    public String getRuleState() { return ruleState; }
    public String getRiskLevel() { return riskLevel; }
    public String getSuggestion() { return suggestion; }
    public String getRuleType() { return ruleType; }
    public String getTenantId() { return tenantId; }
    public String getChannel() { return channel; }
    public List<Condition> getConditions() { return conditions; }
    public List<String> getFilterList() { return filterList; }
    public String getFilterListFieldName() { return filterListFieldName; }
}
