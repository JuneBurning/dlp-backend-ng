package com.dlp.flink.netsec;

import com.dlp.flink.cep.AlertSink;
import com.dlp.flink.cep.SingleMatchToAlert;
import com.dlp.flink.cep.annotation.CepModule;
import com.dlp.flink.config.JobConfig;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.model.Alert;
import org.apache.flink.cep.CEP;
import org.apache.flink.cep.PatternStream;
import org.apache.flink.cep.pattern.Pattern;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.api.windowing.time.Time;

/**
 * 端口扫描检测器（移植自 secbrain {@code PortScanCep}）。
 *
 * <p>CEP 模式：同一 (tenant, asset, srcIp) 在窗口内发起 ≥ minCount 次连接（源 IP 非白名单）。
 */
@CepModule
public class PortScanDetector implements com.dlp.flink.cep.CepModuleInterface {

    public static final String RULE_ID = "netsec.portscan";

    @Override
    public void registerCEP(StreamExecutionEnvironment env, String jobName) {
        JobConfig cfg = JobConfig.load();
        DataStream<NetworkEvent> stream = NetworkStreams.networkEvents(env, cfg);

        Pattern<NetworkEvent, ?> pattern = Pattern.<NetworkEvent>begin("e")
                .where(new PortScanCondition(cfg.portScanIpWhitelist()))
                .times(cfg.portScanMinCount())
                .within(Time.minutes(cfg.windowMinutes()));

        long bucketMs = cfg.windowMinutes() * 60_000L;
        PatternStream<NetworkEvent> ps = CEP.pattern(
                stream.keyBy(e -> e.tenantId + "|" + e.assetId + "|" + e.srcIp), pattern);

        DataStream<Alert> alerts = ps.process(new SingleMatchToAlert<>(e -> Alerts.of(
                e.tenantId, RULE_ID, "network", AlertSeverity.MEDIUM, 55,
                e.eventId, e.assetId + ":" + e.srcIp, e.timestamp / bucketMs)));

        AlertSink.sinkTo(alerts, cfg.bootstrap());
    }
}
