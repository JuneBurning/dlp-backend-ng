package com.dlp.flink.cep;

import com.dlp.platform.common.model.Alert;
import org.apache.flink.connector.kafka.sink.KafkaSink;
import org.apache.flink.streaming.api.datastream.DataStream;

import com.dlp.flink.io.KafkaEndpoints;

/**
 * 告警汇工具（移植自 secbrain {@code BaseEventParse} 的 sink 部分）。
 * 把 {@link Alert} 流以 {@link com.dlp.flink.io.Envelope} 信封汇到 Kafka {@code alert-events}，
 * 与 Spring 侧 {@code KafkaEventBus} 订阅者（xdr/soar/dlp-center）线格式一致。
 */
public final class AlertSink {

    private AlertSink() {
    }

    /** 汇到 alert-events。 */
    public static void sinkTo(DataStream<Alert> alerts, String bootstrap) {
        KafkaSink<Alert> sink = KafkaEndpoints.alertSink(bootstrap);
        alerts.sinkTo(sink).name("alert-events-sink").uid("alert-events-sink");
    }
}
