package com.dlp.platform.common.storage.kafka;

import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.EventBusMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * KafkaEventBus 信封 serde + 派发单测（无需真实 Broker）。
 * publish 把 payload 封装为 Envelope 并经 KafkaTemplate.send 发送；
 * 模拟消费者把发出的 byte[] 经 onRecord 反序列化回具体类型并回调订阅者。
 */
class KafkaEventBusTest {

    @Test
    void publishSerializesEnvelopeAndDispatchRestoresPayloadType() {
        @SuppressWarnings("unchecked")
        org.springframework.kafka.core.KafkaTemplate<String, byte[]> template = mock();
        ObjectMapper mapper = new ObjectMapper();
        KafkaEventBus bus = new KafkaEventBus(template, null, mapper, "test-group");

        List<EventBusMessage> received = new ArrayList<>();
        bus.subscribe("alert-events", received::add); // running=false，不启动容器

        Alert alert = new Alert("aid", "t-default", "rule-1", AlertSeverity.HIGH,
                0.8, List.of("ev-1"), AlertStatus.NEW, "dlp");
        bus.publish("alert-events", "t-default", "t-default", alert);

        // 验证已通过 KafkaTemplate 发送，捕获 envelope bytes
        ArgumentCaptor<byte[]> bytes = ArgumentCaptor.forClass(byte[].class);
        verify(template).send(eq("alert-events"), eq("t-default"), bytes.capture());

        // 模拟消费者：把发出的 bytes 经 onRecord 回灌
        ConsumerRecord<String, byte[]> record =
                new ConsumerRecord<>("alert-events", 0, 5L, "t-default", bytes.getValue());
        bus.onRecord(record);

        assertThat(received).hasSize(1);
        EventBusMessage msg = received.get(0);
        assertThat(msg.topic()).isEqualTo("alert-events");
        assertThat(msg.tenantId()).isEqualTo("t-default");
        assertThat(msg.key()).isEqualTo("t-default");
        assertThat(msg.offset()).isEqualTo(5L);
        assertThat(msg.payload()).isInstanceOf(Alert.class);
        Alert back = (Alert) msg.payload();
        assertThat(back.alertId()).isEqualTo("aid");
        assertThat(back.ruleId()).isEqualTo("rule-1");
        assertThat(back.severity()).isEqualTo(AlertSeverity.HIGH);
        assertThat(back.domain()).isEqualTo("dlp");
    }
}
