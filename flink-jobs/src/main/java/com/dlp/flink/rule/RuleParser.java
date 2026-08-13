package com.dlp.flink.rule;

import com.googlecode.aviator.AviatorEvaluator;
import com.googlecode.aviator.Expression;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 规则解析器（移植自 secbrain {@code RuleParser}，JDK 17 + Aviator 5.x）。
 *
 * <p>把 {@link Rule#conditions} 预处理后拼成 Aviator 布尔表达式，由 {@link RuleRunner} 求值。
 * 支持：contains / not contains / equals / not equals / ==/!=/&lt;/&gt;/&lt;=/&gt;= / is empty / =~（正则）。
 * groupType: and→{@code &&}，or→{@code ||}。
 */
public final class RuleParser {

    private static final Logger log = LoggerFactory.getLogger(RuleParser.class);

    private RuleParser() {
    }

    /** 由 Rule 构造 Aviator 表达式字符串。 */
    public static String constructExpression(Rule rule) {
        if (rule.conditions == null || rule.conditions.isEmpty()) {
            return "true";
        }
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Rule.Condition c : rule.conditions) {
            String op = normalizeOp(c.operation);
            String join = normalizeGroup(c.groupType);
            if (!first && join != null) {
                sb.append(' ').append(join).append(' ');
            }
            sb.append(operand(c, op));
            first = false;
        }
        return sb.toString();
    }

    /** 编译为 Aviator Expression（缓存）。 */
    public static Expression compile(Rule rule) {
        String expr = constructExpression(rule);
        log.debug("规则 {} 表达式: {}", rule.ruleID, expr);
        return AviatorEvaluator.compile(expr, true);
    }

    private static String operand(Rule.Condition c, String op) {
        String left = c.leftParameter == null ? "nil" : c.leftParameter;
        String right = c.rightParameter == null ? "nil" : quote(c.rightParameter);
        switch (op) {
            case "contains":
                return "string.contains(" + left + ", " + right + ")";
            case "not contains":
                return "!(string.contains(" + left + ", " + right + "))";
            case "is empty":
                return "is_empty(" + left + ")";
            case "=~":
                return "string.matches(" + left + ", " + right + ")";
            default:
                return left + " " + op + " " + right;
        }
    }

    private static String normalizeOp(String op) {
        if (op == null) {
            return "==";
        }
        return switch (op.trim()) {
            case "contains", "包含（忽略大小写）", "包含" -> "contains";
            case "not contains", "不包含（忽略大小写）", "不包含" -> "not contains";
            case "equals", "等于（忽略大小写）", "等于" -> "==";
            case "not equals", "不等于" -> "!=";
            case "is empty", "为空" -> "is empty";
            case "=~", "匹配（忽略大小写）", "匹配" -> "=~";
            case "==" -> "==";
            case "!=" -> "!=";
            case "<" -> "<";
            case ">" -> ">";
            case "<=" -> "<=";
            case ">=" -> ">=";
            default -> op.trim();
        };
    }

    private static String normalizeGroup(String g) {
        if (g == null) {
            return "&&";
        }
        return switch (g.trim()) {
            case "&&" -> "&&";
            case "||" -> "||";
            case "and", "AND" -> "&&";
            case "or", "OR" -> "||";
            default -> "&&";
        };
    }

    /** 右参数：纯数字/布尔不加引号，其余加引号。 */
    private static String quote(String v) {
        if (v == null) {
            return "nil";
        }
        String t = v.trim();
        if (t.isEmpty()) {
            return "''";
        }
        if (t.equals("true") || t.equals("false")) {
            return t;
        }
        if (isNumeric(t)) {
            return t;
        }
        // 已带引号则原样
        if ((t.startsWith("'") && t.endsWith("'")) || (t.startsWith("\"") && t.endsWith("\""))) {
            return t;
        }
        return "'" + t.replace("'", "\\'") + "'";
    }

    private static boolean isNumeric(String s) {
        try {
            Double.parseDouble(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** 规则可见的字段名集合（用于事件 map 取值时的白名单，移植源码 filterList）。 */
    public static Set<String> referencedFields(Rule rule) {
        Set<String> fields = new HashSet<>();
        if (rule.conditions == null) {
            return fields;
        }
        for (Rule.Condition c : rule.conditions) {
            if (c.leftParameter != null && !isLiteral(c.leftParameter)) {
                fields.add(c.leftParameter);
            }
        }
        return fields;
    }

    private static boolean isLiteral(String s) {
        return s.startsWith("'") || s.startsWith("\"") || isNumeric(s);
    }
}
