package com.dlp.platform.etl.stage;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.etl.pipeline.EtlContext;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NormalizeStageTest {

    private final NormalizeStage stage = new NormalizeStage();

    @Test
    void derivesChannelBySourceType() {
        assertThat(NormalizeStage.deriveChannel("FILE", Map.of())).isEqualTo(Channel.FILE);
        assertThat(NormalizeStage.deriveChannel("EMAIL", Map.of())).isEqualTo(Channel.EMAIL);
        assertThat(NormalizeStage.deriveChannel("CLOUD", Map.of())).isEqualTo(Channel.CLOUD);
        assertThat(NormalizeStage.deriveChannel("SIEM", Map.of())).isEqualTo(Channel.NETWORK);
        assertThat(NormalizeStage.deriveChannel("SYSLOG", Map.of())).isEqualTo(Channel.NETWORK);
    }

    @Test
    void channelFieldOverridesWhenPresent() {
        assertThat(NormalizeStage.deriveChannel("HTTP", Map.of("channel", "im"))).isEqualTo(Channel.IM);
    }

    @Test
    void buildsTelemetryEventWithCanonicalFields() {
        EtlContext ctx = EtlContext.init("{\"host\":\"H1\",\"user\":\"U1\",\"ip\":\"10.0.0.1\",\"eventId\":\"e-9\"}", "SIEM", "t1", "tr");
        ctx.setParsed(Map.of("host", "H1", "user", "U1", "ip", "10.0.0.1", "eventId", "e-9"));
        stage.process(ctx);

        assertThat(ctx.getNormalized()).isNotNull();
        assertThat(ctx.getNormalized().eventId()).isEqualTo("e-9");
        assertThat(ctx.getNormalized().tenantId()).isEqualTo("t1");
        assertThat(ctx.getNormalized().channel()).isEqualTo(Channel.NETWORK);
        assertThat(ctx.getNormalized().source().ip()).isEqualTo("10.0.0.1");
        assertThat(ctx.getNormalized().labels()).containsEntry("sourceType", "SIEM");
        assertThat(ctx.getNormalized().labels()).containsEntry("domain", "network");
    }

    @Test
    void generatesEventIdWhenMissing() {
        EtlContext ctx = EtlContext.init("{}", "HTTP", "t1", "tr");
        ctx.setParsed(Map.of());
        stage.process(ctx);
        assertThat(ctx.getNormalized().eventId()).isNotBlank();
    }
}
