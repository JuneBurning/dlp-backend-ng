package com.dlp.platform.etl.pipeline;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * 责任链骨架测试：断言 forward 顺序 + dirty 标记后仍到达末端 stage（借鉴 VerifyPipeline 不中断链）。
 */
class EtlPipelineChainTest {

    private static class RecordingStage extends PipelineBase<EtlContext> {
        final String id;
        final List<String> order;

        RecordingStage(String id, List<String> order) {
            super(id);
            this.id = id;
            this.order = order;
        }

        @Override
        public void process(EtlContext ctx) {
            order.add(id);
            forward(ctx);
        }
    }

    @Test
    void buildAndRunExecutesStagesInOrder() {
        List<String> order = new ArrayList<>();
        PipelineBase<EtlContext> chain = new PipelineBuilder<EtlContext>()
                .add(new RecordingStage("a", order))
                .add(new RecordingStage("b", order))
                .add(new RecordingStage("c", order))
                .build();

        chain.process(EtlContext.init("raw", "HTTP", "t1", "tr1"));

        assertThat(order).containsExactly("a", "b", "c");
    }

    @Test
    void dirtyFlagStillReachesFinalStage() {
        List<String> order = new ArrayList<>();
        class MarkDirtyStage extends PipelineBase<EtlContext> {
            MarkDirtyStage() { super("markDirty"); }
            @Override
            public void process(EtlContext ctx) {
                ctx.setDirty(true);
                order.add("markDirty");
                forward(ctx);
            }
        }
        RecordingStage publish = new RecordingStage("publish", order);

        new PipelineBuilder<EtlContext>().add(new MarkDirtyStage()).add(publish).build()
                .process(EtlContext.init("raw", "HTTP", "t1", "tr1"));

        assertThat(order).containsExactly("markDirty", "publish");
    }

    @Test
    void buildEmptyThrows() {
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> new PipelineBuilder<EtlContext>().build());
    }
}
