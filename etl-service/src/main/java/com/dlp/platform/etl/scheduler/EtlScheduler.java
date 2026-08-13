package com.dlp.platform.etl.scheduler;

import com.dlp.platform.etl.handler.EtlHandler;
import com.dlp.platform.etl.repository.SourceConfigStore;
import com.dlp.platform.etl.source.Poller;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 批量轮询调度器（仿 {@code RetentionScheduler}）。
 * 周期（默认 30s）遍历租户源配置，按 sourceType 选 {@link Poller} 拉取一批原始报文，
 * 逐条 push 进 {@link EtlHandler}。ShedLock 保证多实例单周期单实例执行。
 * <p>双触发模型之一（定时批量）；与 {@code EventBusSource}（事件驱动）互补。
 */
@Component
public class EtlScheduler {

    private static final Logger log = LoggerFactory.getLogger(EtlScheduler.class);

    private final SourceConfigStore configStore;
    private final EtlHandler handler;
    private final List<Poller> pollers;

    public EtlScheduler(SourceConfigStore configStore, EtlHandler handler, List<Poller> pollers) {
        this.configStore = configStore;
        this.handler = handler;
        this.pollers = pollers;
    }

    @Scheduled(fixedDelayString = "${dlp.etl.fixed-delay-ms:30000}")
    @SchedulerLock(name = "etl-batch-poll", lockAtMostFor = "PT5M")
    public void runBatchPoll() {
        for (SourceConfigStore.SourceConfig cfg : configStore.all()) {
            if (!cfg.enabled()) {
                continue;
            }
            for (Poller p : pollers) {
                if (!p.supports(cfg.sourceType())) {
                    continue;
                }
                List<String> batch;
                try {
                    batch = p.poll(cfg);
                } catch (Exception e) {
                    log.warn("轮询失败 tenant={} src={}: {}", cfg.tenantId(), cfg.sourceType(), e.getMessage());
                    continue;
                }
                for (String raw : batch) {
                    handler.ingest(raw, cfg.sourceType(), cfg.tenantId());
                }
            }
        }
    }
}
