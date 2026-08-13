package com.dlp.platform.etl.pipeline;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** {@link EtlContext} 数据载体单测：init/addTiming/setters/getters。 */
class EtlContextTest {

    @Test
    void initSetsFieldsAndStartTiming() {
        EtlContext ctx = EtlContext.init("raw", "SIEM", "t1", "tr-1");
        assertThat(ctx.getRawInput()).isEqualTo("raw");
        assertThat(ctx.getSourceType()).isEqualTo("SIEM");
        assertThat(ctx.getTenantId()).isEqualTo("t1");
        assertThat(ctx.getTraceId()).isEqualTo("tr-1");
        assertThat(ctx.getTimeMap()).containsKey("start_time");
        assertThat(ctx.getMetadata()).containsKey("ingestedAt");
        assertThat(ctx.isDirty()).isFalse();
        assertThat(ctx.getParsed()).isNull();
    }

    @Test
    void addTimingRecordsStageCost() {
        EtlContext ctx = EtlContext.init("raw", "SIEM", "t1", "tr-1");
        ctx.addTiming("parseStage", 5L);
        ctx.addTiming("publishStage", 12L);
        assertThat(ctx.getTimeMap())
                .containsEntry("parseStage", 5L)
                .containsEntry("publishStage", 12L)
                .containsKey("start_time");
    }

    @Test
    void settersMutateCarrier() {
        EtlContext ctx = EtlContext.init("raw", "SIEM", "t1", "tr-1");
        ctx.setParsed(Map.of("host", "h1"));
        TelemetryEvent event = new TelemetryEvent("e-1", "t1", Channel.NETWORK, Instant.now(),
                new TelemetryEvent.EventSource(null, "h1", null, null), Map.of(), Map.of());
        ctx.setNormalized(event);
        ctx.setChannel(Channel.NETWORK);
        ctx.setDirty(true);
        ctx.setError("bad");
        ctx.setTraceId("tr-2");

        assertThat(ctx.getParsed()).containsEntry("host", "h1");
        assertThat(ctx.getNormalized()).isEqualTo(event);
        assertThat(ctx.getChannel()).isEqualTo(Channel.NETWORK);
        assertThat(ctx.isDirty()).isTrue();
        assertThat(ctx.getError()).isEqualTo("bad");
        assertThat(ctx.getTraceId()).isEqualTo("tr-2");
    }

    @Test
    void metadataIsMutable() {
        EtlContext ctx = EtlContext.init("raw", "SIEM", "t1", "tr-1");
        ctx.getMetadata().put("custom", "v");
        assertThat(ctx.getMetadata()).containsEntry("custom", "v");
    }
}
