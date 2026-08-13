package com.dlp.flink.rule;

import com.dlp.flink.cep.AlertSink;
import com.dlp.flink.cep.annotation.CepModule;
import com.dlp.flink.config.JobConfig;
import com.dlp.flink.io.KafkaEndpoints;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.model.TelemetryEvent;
import org.apache.flink.streaming.api.datastream.BroadcastStream;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;

/**
 * 规则引擎检测器（移植自 secbrain {@code UserRuleEngine} 架构）。
 *
 * <p>policy-updates → {@link PolicyToRuleRunner} → 广播态；raw-events-network（keyBy tenantId）
 * connect 广播流 → {@link DynamicRuleEvaluator} 求值 → Alert 汇到 alert-events。
 * 规则热加载由广播态实时收敛，无需重启作业。
 */
@CepModule
public class RuleEngineDetector implements com.dlp.flink.cep.CepModuleInterface {

    @Override
    public void registerCEP(StreamExecutionEnvironment env, String jobName) {
        JobConfig cfg = JobConfig.load();
        String rulesGroup = cfg.groupId() + "-rules";

        // 广播流：policy-updates → RuleRunner（仅高级 schema 规则）
        DataStream<RuleRunner> ruleStream = env.fromSource(
                        KafkaEndpoints.policySource(cfg.bootstrap(), rulesGroup),
                        org.apache.flink.api.common.eventtime.WatermarkStrategy.noWatermarks(),
                        "policy-updates")
                .map(new PolicyToRuleRunner())
                .filter(java.util.Objects::nonNull)
                .name("policy-to-rulerunner")
                .uid("policy-to-rulerunner");
        BroadcastStream<RuleRunner> broadcast = ruleStream.broadcast(DynamicRuleEvaluator.RULE_STATE);

        // 主流：raw-events → keyBy tenantId
        DataStream<TelemetryEvent> raw = env.fromSource(
                KafkaEndpoints.rawEventsSource(cfg.bootstrap(), cfg.rawTopics(), rulesGroup),
                KafkaEndpoints.telemetryWatermarks(java.time.Duration.ofMinutes(1)),
                "raw-events-rule-engine");

        DataStream<Alert> alerts = raw
                .keyBy(TelemetryEvent::tenantId)
                .connect(broadcast)
                .process(new DynamicRuleEvaluator())
                .name("dynamic-rule-evaluator")
                .uid("dynamic-rule-evaluator");

        AlertSink.sinkTo(alerts, cfg.bootstrap());
    }
}
