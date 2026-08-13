package com.dlp.flink.netsec;

import com.dlp.flink.cep.AlertSink;
import com.dlp.flink.cep.annotation.CepModule;
import com.dlp.flink.config.JobConfig;
import com.dlp.flink.util.AsyncIocQuery;
import com.dlp.platform.common.model.Alert;
import org.apache.flink.streaming.api.datastream.AsyncDataStream;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;

import java.util.concurrent.TimeUnit;

/**
 * 恶意 IP 检测器（移植自 secbrain {@code MaliciousIpCep}）。
 *
 * <p>非 CEP 路径：对网络连接事件的源/目的 IP 做 {@link AsyncIocQuery}（布隆预筛 + Caffeine 缓存 + IOC 集）。
 * 命中 → {@link Alert}（ruleId={@code netsec.malicious_ip}）汇到 alert-events。
 */
@CepModule
public class MaliciousIpDetector implements com.dlp.flink.cep.CepModuleInterface {

    @Override
    public void registerCEP(StreamExecutionEnvironment env, String jobName) {
        JobConfig cfg = JobConfig.load();
        DataStream<NetworkEvent> stream = NetworkStreams.networkEvents(env, cfg);

        DataStream<Alert> alerts = AsyncDataStream
                .unorderedWait(stream, new AsyncIocQuery(cfg), 10, TimeUnit.SECONDS, 100)
                .name("malicious-ip-async")
                .uid("malicious-ip-async");

        AlertSink.sinkTo(alerts, cfg.bootstrap());
    }
}
