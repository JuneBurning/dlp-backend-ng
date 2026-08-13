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
 * DDoS 检测器（移植自 secbrain {@code DDosCep}）。
 *
 * <p>CEP 模式：同一 (tenant, asset, dstPort) 在窗口内出现 ≥ minCount 次连接（目的端口非业务白名单）。
 */
@CepModule
public class DDosDetector implements com.dlp.flink.cep.CepModuleInterface {

    public static final String RULE_ID = "netsec.ddos";

    @Override
    public void registerCEP(StreamExecutionEnvironment env, String jobName) {
        JobConfig cfg = JobConfig.load();
        DataStream<NetworkEvent> stream = NetworkStreams.networkEvents(env, cfg);

        Pattern<NetworkEvent, ?> pattern = Pattern.<NetworkEvent>begin("e")
                .where(new DDosCondition(cfg.ddosPortWhitelist()))
                .times(cfg.ddosMinCount())
                .within(Time.minutes(cfg.windowMinutes()));

        long bucketMs = cfg.windowMinutes() * 60_000L;
        PatternStream<NetworkEvent> ps = CEP.pattern(
                stream.keyBy(e -> e.tenantId + "|" + e.assetId + "|" + e.dstPort), pattern);

        DataStream<Alert> alerts = ps.process(new SingleMatchToAlert<>(e -> Alerts.of(
                e.tenantId, RULE_ID, "network", AlertSeverity.CRITICAL, 85,
                e.eventId, e.assetId + ":" + e.dstPort, e.timestamp / bucketMs)));

        AlertSink.sinkTo(alerts, cfg.bootstrap());
    }
}
