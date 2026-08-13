package com.dlp.platform.stream.persistence;

import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.DlqEntry;
import com.dlp.platform.common.storage.DlqStore;
import com.dlp.platform.common.storage.EventSink;
import com.dlp.platform.common.tenant.SecurityAuditAlerter;
import com.dlp.platform.stream.config.StreamProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 死信队列重试处理器（Req 14.3/14.4）。
 * 指数退避（初始 1s、倍增 2、上限 60s）最多重试 10 次；耗尽后保留于 DLQ 并触发持久化失败告警。
 * 暴露 processDue(now) 供调度器或测试同步驱动。
 */
@Component
public class DlqRetryProcessor {

    private static final Logger log = LoggerFactory.getLogger(DlqRetryProcessor.class);

    private final DlqStore dlqStore;
    private final EventSink eventSink;
    private final SecurityAuditAlerter alerter;
    private final StreamProperties props;

    public DlqRetryProcessor(DlqStore dlqStore, EventSink eventSink, SecurityAuditAlerter alerter, StreamProperties props) {
        this.dlqStore = dlqStore;
        this.eventSink = eventSink;
        this.alerter = alerter;
        this.props = props;
    }

    /**
     * 处理所有到期的死信条目。返回本次处理的条数。
     */
    public int processDue(Instant now) {
        int processed = 0;
        for (DlqEntry entry : dlqStore.dueNow(now)) {
            processed++;
            TelemetryEvent event = (TelemetryEvent) entry.payload();
            if (eventSink.persist(event)) {
                dlqStore.remove(entry.id());
                log.info("死信重试成功 eventId={}", event.eventId());
                continue;
            }
            int attempts = entry.attempts() + 1;
            if (attempts >= props.dlqMaxAttempts()) {
                DlqEntry exhausted = new DlqEntry(
                        entry.id(), entry.topic(), entry.tenantId(), entry.payload(),
                        attempts, null, entry.firstAttemptAt(),
                        "persist failed after " + attempts + " attempts");
                dlqStore.markExhausted(exhausted);
                alerter.alertPersistenceFailure(entry.tenantId(), event.eventId(),
                        "persist failed after " + attempts + " attempts");
                log.warn("死信耗尽重试，标记最终失败 eventId={} tenantId={}", event.eventId(), entry.tenantId());
            } else {
                long delay = backoffMs(attempts);
                DlqEntry updated = new DlqEntry(
                        entry.id(), entry.topic(), entry.tenantId(), entry.payload(),
                        attempts, now.plusMillis(delay), entry.firstAttemptAt(),
                        "retry " + attempts + " failed");
                dlqStore.update(updated);
                log.debug("死信重试失败，{}ms 后重试 eventId={}", delay, event.eventId());
            }
        }
        return processed;
    }

    /**
     * 指数退避延迟（毫秒）：initial * 2^attempts，上限 max。
     * attempts=1 → initial；attempts=2 → 2*initial；…（Req 14.3：初始 1s、倍增 2、上限 60s）。
     */
    public long backoffMs(int attempts) {
        if (attempts < 1) {
            attempts = 1;
        }
        long delay = props.dlqInitialIntervalMs() << attempts; // initial * 2^attempts
        return Math.min(delay, props.dlqMaxIntervalMs());
    }
}
