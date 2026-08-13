package com.dlp.flink.io;

import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.EntityRiskScoreUpdate;
import com.dlp.platform.common.model.PeerDeviationUpdate;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 flink-jobs 的 Envelope 信封与 platform-common KafkaEventBus.Envelope 线格式一致：
 * 序列化为 byte[] 后可被 readEnvelope 还原，payload 子树可还原为 Alert record。
 */
class EnvelopeRoundtripTest {

    @Test
    void alertEnvelopeRoundtrips() {
        Alert alert = new Alert("alert-1", "tenant-1", "netsec.bruteforce",
                AlertSeverity.HIGH, 70, List.of("ev-1"), AlertStatus.NEW, "network");

        byte[] bytes = JsonCodecs.writeEnvelope(alert, "tenant-1");
        Envelope env = JsonCodecs.readEnvelope(bytes);

        assertThat(env.tenantId()).isEqualTo("tenant-1");
        assertThat(env.type()).isEqualTo(Alert.class.getName());
        assertThat(env.publishedAt()).isNotBlank();

        Alert restored = JsonCodecs.treeToValue(env.payload(), Alert.class);
        assertThat(restored.alertId()).isEqualTo("alert-1");
        assertThat(restored.tenantId()).isEqualTo("tenant-1");
        assertThat(restored.ruleId()).isEqualTo("netsec.bruteforce");
        assertThat(restored.severity()).isEqualTo(AlertSeverity.HIGH);
        assertThat(restored.riskScore()).isEqualTo(70.0);
        assertThat(restored.relatedEventIds()).containsExactly("ev-1");
        assertThat(restored.status()).isEqualTo(AlertStatus.NEW);
        assertThat(restored.domain()).isEqualTo("network");
    }

    @Test
    void peerDeviationEnvelopeRoundtrips() {
        PeerDeviationUpdate pd = new PeerDeviationUpdate("t1", EntityType.HOST, "h-1", "event_count",
                50.0, 10.0, 75.0, 2.5, Instant.parse("2024-01-01T00:00:00Z"));

        byte[] bytes = JsonCodecs.writeEnvelope(pd, "t1");
        Envelope env = JsonCodecs.readEnvelope(bytes);
        assertThat(env.type()).isEqualTo(PeerDeviationUpdate.class.getName());

        PeerDeviationUpdate restored = JsonCodecs.treeToValue(env.payload(), PeerDeviationUpdate.class);
        assertThat(restored.tenantId()).isEqualTo("t1");
        assertThat(restored.entityType()).isEqualTo(EntityType.HOST);
        assertThat(restored.metric()).isEqualTo("event_count");
        assertThat(restored.z()).isEqualTo(2.5);
        assertThat(restored.cohortMean()).isEqualTo(50.0);
    }

    @Test
    void riskScoreEnvelopeRoundtrips() {
        EntityRiskScoreUpdate rs = new EntityRiskScoreUpdate("t1", EntityType.USER, "u-1", 73.5,
                Instant.parse("2024-01-01T00:00:00Z"));

        byte[] bytes = JsonCodecs.writeEnvelope(rs, "t1");
        Envelope env = JsonCodecs.readEnvelope(bytes);
        assertThat(env.type()).isEqualTo(EntityRiskScoreUpdate.class.getName());

        EntityRiskScoreUpdate restored = JsonCodecs.treeToValue(env.payload(), EntityRiskScoreUpdate.class);
        assertThat(restored.tenantId()).isEqualTo("t1");
        assertThat(restored.entityType()).isEqualTo(EntityType.USER);
        assertThat(restored.riskScore()).isEqualTo(73.5);
    }
}
