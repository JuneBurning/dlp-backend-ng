package com.dlp.platform.etl.stage;

import com.dlp.platform.etl.pipeline.EtlContext;
import com.dlp.platform.etl.pipeline.PipelineBase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 校验 stage（借鉴 secbrain data-etl {@code VerifyPipeline}）。
 * 必要字段检查：normalized 非空、tenantId 非空（TenantGuard）、channel 非空、timestamp 非空。
 * 失败时标记 {@code ctx.dirty=true} + error + warn，<b>不中断链</b>仍 forward，让 PublishStage 路由到 DLQ。
 */
@Component
public class ValidateStage extends PipelineBase<EtlContext> {

    private static final Logger log = LoggerFactory.getLogger(ValidateStage.class);

    public ValidateStage() {
        super("validateStage");
    }

    @Override
    public void process(EtlContext ctx) {
        long start = System.currentTimeMillis();
        List<String> problems = new ArrayList<>();
        if (ctx.getNormalized() == null) {
            problems.add("normalized 为空（normalize 失败）");
        } else {
            if (ctx.getNormalized().tenantId() == null || ctx.getNormalized().tenantId().isBlank()) {
                problems.add("tenantId 为空");
            }
            if (ctx.getNormalized().channel() == null) {
                problems.add("channel 为空");
            }
            if (ctx.getNormalized().timestamp() == null) {
                problems.add("timestamp 为空");
            }
        }
        if (!problems.isEmpty()) {
            ctx.setDirty(true);
            ctx.setError(String.join("; ", problems));
            log.warn("[validateStage] 脏数据 trace={} src={}: {}", ctx.getTraceId(), ctx.getSourceType(), ctx.getError());
        }
        forward(ctx);
        logCostTime(name, start);
    }
}
