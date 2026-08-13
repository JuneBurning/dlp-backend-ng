package com.dlp.platform.stream.persistence;

import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.storage.Topics;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

/**
 * 时序存储写入器（合并运行时）。订阅 alert-events → 每条检测告警写一个时序数据点
 * 到 TimeSeriesStore（ClickHouse 抽象），供合规报表 SLA/趋势真聚合（非罐头）。
 */
@Component
public class TimeSeriesBuilder {

    private final EventBus eventBus;
    private final TimeSeriesStore timeSeriesStore;

    public TimeSeriesBuilder(EventBus eventBus, TimeSeriesStore timeSeriesStore) {
        this.eventBus = eventBus;
        this.timeSeriesStore = timeSeriesStore;
    }

    @PostConstruct
    public void subscribe() {
        eventBus.subscribe(Topics.ALERT_EVENTS, this::onMessage);
    }

    private void onMessage(EventBusMessage message) {
        if (message.payload() instanceof Alert alert) {
            timeSeriesStore.write(alert.tenantId(), "alerts",
                    Map.of("alertId", alert.alertId(), "ruleId", alert.ruleId(),
                            "severity", alert.severity().getCode(), "domain", alert.domain()),
                    Instant.now());
        }
    }
}
