package com.dlp.platform.etl.stage;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.etl.pipeline.EtlContext;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ValidateStage} 单元测试。
 * 注：{@link TelemetryEvent} record 紧凑构造器已强制 tenantId/channel/timestamp 非空，
 * 故 stage 中这些校验分支不可达；唯一可达的脏数据路径是 normalize 未产出（normalized=null）。
 */
class ValidateStageTest {

    private final ValidateStage stage = new ValidateStage();

    private TelemetryEvent event() {
        return new TelemetryEvent("e-1", "t1", Channel.NETWORK, Instant.now(),
                new TelemetryEvent.EventSource("a", "h", "u", "ip"), Map.of(), Map.of());
    }

    @Test
    void validEventNotDirty() {
        EtlContext ctx = EtlContext.init("{}", "HTTP", "t1", "tr1");
        ctx.setNormalized(event());
        stage.process(ctx);
        assertThat(ctx.isDirty()).isFalse();
        assertThat(ctx.getError()).isNull();
    }

    @Test
    void nullNormalizedMarksDirtyAndDoesNotThrow() {
        EtlContext ctx = EtlContext.init("{}", "HTTP", "t1", "tr1");
        ctx.setNormalized(null);
        stage.process(ctx); // 不应抛
        assertThat(ctx.isDirty()).isTrue();
        assertThat(ctx.getError()).contains("normalized");
    }
}
