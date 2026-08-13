package com.dlp.platform.etl.stage;

import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.DlqEntry;
import com.dlp.platform.common.storage.DlqStore;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.etl.pipeline.EtlContext;
import com.dlp.platform.etl.pipeline.PipelineBase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * 发布 stage（替 secbrain data-etl {@code ProduceKafkaPipeline}）。
 * <p>核心交接契约：将规范化 {@link TelemetryEvent} 发布到 {@link Topics#rawEvents(String)}（按 channel.code），
 * flink-jobs 订阅该 topic 全通道做 CEP 检测/UEBA 基线，RawEventConsumer 做持久化，零改动消费。
 * <p>脏数据不入 raw-events（避免喂坏数据给检测），改为入 {@link DlqStore} 重试。
 * 注意：脏数据不回发到 {@link Topics#EXTERNAL_EVENTS}（那是 EventBusSource 输入 topic，会形成回环）。
 */
@Component
public class PublishStage extends PipelineBase<EtlContext> {

    private static final Logger log = LoggerFactory.getLogger(PublishStage.class);

    private final EventBus eventBus;
    private final DlqStore dlqStore;

    public PublishStage(EventBus eventBus, DlqStore dlqStore) {
        super("publishStage");
        this.eventBus = eventBus;
        this.dlqStore = dlqStore;
    }

    @Override
    public void process(EtlContext ctx) {
        long start = System.currentTimeMillis();
        if (ctx.isDirty() || ctx.getNormalized() == null) {
            enqueueDlq(ctx);
            log.debug("[publishStage] 脏数据入 DLQ trace={} src={}", ctx.getTraceId(), ctx.getSourceType());
        } else {
            TelemetryEvent event = ctx.getNormalized();
            String topic = Topics.rawEvents(event.channel().getCode());
            eventBus.publish(topic, ctx.getTenantId(), ctx.getTenantId(), event);
            log.debug("[publishStage] 发布 topic={} trace={} eventId={}", topic, ctx.getTraceId(), event.eventId());
        }
        forward(ctx);
        logCostTime(name, start);
    }

    private void enqueueDlq(EtlContext ctx) {
        DlqEntry entry = new DlqEntry(
                UUID.randomUUID().toString(),
                Topics.rawEvents(ctx.getChannel() != null ? ctx.getChannel().getCode() : "network"),
                ctx.getTenantId(),
                ctx.getRawInput(),
                0,
                Instant.now(),
                Instant.now(),
                ctx.getError()
        );
        try {
            dlqStore.enqueue(entry);
        } catch (Exception e) {
            log.error("[publishStage] DLQ 入队失败 trace={}: {}", ctx.getTraceId(), e.getMessage());
        }
    }
}
