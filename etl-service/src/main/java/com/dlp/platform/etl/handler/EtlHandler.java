package com.dlp.platform.etl.handler;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.etl.config.EtlProperties;
import com.dlp.platform.etl.pipeline.EtlContext;
import com.dlp.platform.etl.pipeline.PipelineBase;
import com.dlp.platform.etl.pipeline.PipelineBuilder;
import com.dlp.platform.etl.repository.EtlRunStore;
import com.dlp.platform.etl.stage.EnrichStage;
import com.dlp.platform.etl.stage.NormalizeStage;
import com.dlp.platform.etl.stage.ParseStage;
import com.dlp.platform.etl.stage.PublishStage;
import com.dlp.platform.etl.stage.ValidateStage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * ETL 编排器（借签 secbrain data-etl {@code VehicleHandler}）。
 * <p>构造注入 5 个 stage；每条报文经 {@link PipelineBuilder} 串成链后跑一次；AtomicLong 计数 + 周期统计。
 * <p>差异：带 tenantId 签名；traceId 用 {@code UUID.nameUUIDFromBytes}（非 VIN MD5）；
 * 设 TenantContextHolder 供 TenantGuard；运行结果落 {@link EtlRunStore}（租户级可观测，Req 14）。
 */
@Component
public class EtlHandler {

    private static final Logger log = LoggerFactory.getLogger(EtlHandler.class);

    private final ParseStage parse;
    private final NormalizeStage normalize;
    private final EnrichStage enrich;
    private final ValidateStage validate;
    private final PublishStage publish;
    private final EtlRunStore runStore;
    private final EtlProperties props;

    private final AtomicLong total = new AtomicLong();
    private final AtomicLong ok = new AtomicLong();
    private final AtomicLong fail = new AtomicLong();

    public EtlHandler(ParseStage parse, NormalizeStage normalize, EnrichStage enrich,
                      ValidateStage validate, PublishStage publish, EtlRunStore runStore,
                      EtlProperties props) {
        this.parse = parse;
        this.normalize = normalize;
        this.enrich = enrich;
        this.validate = validate;
        this.publish = publish;
        this.runStore = runStore;
        this.props = props;
    }

    /** 单一入口：原始报文 → 责任链 → 发布 EventBus。 */
    public void ingest(String raw, String sourceType, String tenantId) {
        String traceId = UUID.nameUUIDFromBytes((raw + tenantId + sourceType).getBytes()).toString();
        EtlContext ctx = EtlContext.init(raw, sourceType, tenantId, traceId);
        String runId = UUID.randomUUID().toString();
        long start = System.currentTimeMillis();
        try {
            TenantContextHolder.set(new TenantContext(tenantId, traceId));
            PipelineBase<EtlContext> chain = new PipelineBuilder<EtlContext>()
                    .add(parse).add(normalize).add(enrich).add(validate).add(publish).build();
            chain.process(ctx);
            ok.incrementAndGet();
            runStore.save(EtlRunStore.EtlRun.done(runId, tenantId, sourceType, start,
                    ctx.isDirty() ? "DIRTY" : "OK", ctx.isDirty() ? 0 : 1, ctx.isDirty() ? 1 : 0,
                    ctx.getError()));
        } catch (Exception e) {
            fail.incrementAndGet();
            runStore.save(EtlRunStore.EtlRun.done(runId, tenantId, sourceType, start,
                    "FAIL", 0, 1, e.getMessage()));
            log.error("[EtlHandler] ingest 失败 tenant={} src={} trace={}: {}", tenantId, sourceType, traceId, e.getMessage());
        } finally {
            TenantContextHolder.clear();
        }
        long n = total.incrementAndGet();
        if (props.statsLogInterval() > 0 && n % props.statsLogInterval() == 0) {
            log.info("[EtlHandler] stats total={} ok={} fail={}", n, ok.get(), fail.get());
        }
    }

    /** 供监控/controller：计数快照。 */
    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("total", total.get());
        m.put("ok", ok.get());
        m.put("fail", fail.get());
        return m;
    }
}
