package com.dlp.flink.rule;

import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.TelemetryEvent;
import org.apache.flink.api.common.state.MapStateDescriptor;
import org.apache.flink.api.common.typeinfo.TypeInformation;
import org.apache.flink.streaming.api.functions.co.KeyedBroadcastProcessFunction;
import org.apache.flink.util.Collector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 动态规则评估器（移植自 secbrain {@code DynamicEventEvaluatorFunction}）。
 *
 * <p>{@link KeyedBroadcastProcessFunction}：主流为 raw-events TelemetryEvent（按 tenantId keyBy），
 * 广播流为 policy-updates → RuleRunner。广播态按 tenantId 存该租户全部活跃规则。
 * 每条事件对所属租户的全部规则做 Aviator 求值，命中 → 产 {@link Alert}。
 *
 * <p>规则热加载：广播元素到达即更新广播态（ACTIVE 加入 / INACTIVE 移除），无需重启作业。
 */
public class DynamicRuleEvaluator extends KeyedBroadcastProcessFunction<String, TelemetryEvent, RuleRunner, Alert> {

    private static final Logger log = LoggerFactory.getLogger(DynamicRuleEvaluator.class);

    public static final MapStateDescriptor<String, java.util.List<RuleRunner>> RULE_STATE =
            new MapStateDescriptor<>("rule-broadcast", String.class,
                    (Class<java.util.List<RuleRunner>>) (Class<?>) java.util.List.class);

    @Override
    public void processElement(TelemetryEvent event, ReadOnlyContext ctx, Collector<Alert> out) {
        String tenantId = event.tenantId();
        List<RuleRunner> rules;
        try {
            rules = ctx.getBroadcastState(RULE_STATE).get(tenantId);
        } catch (Exception e) {
            return;
        }
        if (rules == null || rules.isEmpty()) {
            return;
        }
        Map<String, Object> params = event.payload();
        for (RuleRunner runner : rules) {
            try {
                if (runner.runRuleWithParameters(params)) {
                    out.collect(toAlert(event, runner));
                }
            } catch (Exception e) {
                log.debug("规则评估异常 tenant={} rule={}: {}", tenantId, runner.ruleId(), e.getMessage());
            }
        }
    }

    @Override
    public void processBroadcastElement(RuleRunner runner, Context ctx, Collector<Alert> out) {
        String tenantId = runner.rule().tenantId;
        if (tenantId == null) {
            return;
        }
        try {
            List<RuleRunner> existing = ctx.getBroadcastState(RULE_STATE).get(tenantId);
            List<RuleRunner> list = new ArrayList<>(existing == null ? java.util.List.of() : existing);
            if ("INACTIVE".equalsIgnoreCase(runner.rule().ruleState)) {
                list.removeIf(r -> r.ruleId().equals(runner.ruleId()));
                log.info("移除规则 tenant={} rule={}", tenantId, runner.ruleId());
            } else {
                list.removeIf(r -> r.ruleId().equals(runner.ruleId()));
                list.add(runner);
                log.info("加入规则 tenant={} rule={}", tenantId, runner.ruleId());
            }
            ctx.getBroadcastState(RULE_STATE).put(tenantId, list);
        } catch (Exception e) {
            log.warn("广播态更新失败 rule={}: {}", runner.ruleId(), e.getMessage());
        }
    }

    private static Alert toAlert(TelemetryEvent event, RuleRunner runner) {
        String alertId = "rule-" + UUID.nameUUIDFromBytes(
                (runner.ruleId() + ":" + event.tenantId() + ":" + event.eventId()).getBytes()).toString();
        return new Alert(
                alertId, event.tenantId(), runner.ruleId(), AlertSeverity.HIGH, runner.riskScore(),
                java.util.List.of(event.eventId()), AlertStatus.NEW, "rule-engine");
    }

    /** 广广播流产物类型。 */
    public static TypeInformation<RuleRunner> ruleRunnerType() {
        return TypeInformation.of(RuleRunner.class);
    }
}
