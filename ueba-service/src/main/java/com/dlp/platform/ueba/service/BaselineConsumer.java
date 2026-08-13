package com.dlp.platform.ueba.service;

import com.dlp.platform.common.model.BaselineUpdate;
import com.dlp.platform.common.model.Entity;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.ueba.repository.EntityStore;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * UEBA 基线回流消费者（design.md:220）。
 *
 * <p>消费 flink-jobs 经 {@code ueba-baselines} 产出的多度量 {@link BaselineUpdate}：
 * <ol>
 *   <li>写 {@link TimeSeriesStore}（ClickHouse 时序，每度量一条 series=ueba.baseline.&lt;type&gt;，供历史基线/趋势）；</li>
 *   <li>对主度量 {@code event_count} 更新 {@link EntityStore} 实体 baseline（Nebula ueba_profile）。</li>
 * </ol>
 * 风险评分不再由此处计算——改由 flink-jobs 在线滚动风险引擎经 {@code ueba-risk-scores} 驱动（{@link RiskScoreConsumer}）。
 */
@Component
public class BaselineConsumer {

    private static final Logger log = LoggerFactory.getLogger(BaselineConsumer.class);
    private static final String PRIMARY_METRIC = "event_count";

    private final EventBus eventBus;
    private final EntityStore entityStore;
    private final TimeSeriesStore timeSeriesStore;

    public BaselineConsumer(EventBus eventBus, EntityStore entityStore, TimeSeriesStore timeSeriesStore) {
        this.eventBus = eventBus;
        this.entityStore = entityStore;
        this.timeSeriesStore = timeSeriesStore;
    }

    @PostConstruct
    public void subscribe() {
        eventBus.subscribe(Topics.UEBA_BASELINES, this::onMessage);
    }

    private void onMessage(EventBusMessage message) {
        if (!(message.payload() instanceof BaselineUpdate update)) {
            return;
        }
        try {
            timeSeriesStore.write(update.tenantId(),
                    "ueba.baseline." + update.entityType().getCode(),
                    pointOf(update), update.windowEnd());
            if (PRIMARY_METRIC.equals(update.metric())) {
                Entity.BehaviorBaseline baseline = new Entity.BehaviorBaseline(
                        update.mean(), update.stddev(), update.sampleCount());
                entityStore.updateBaseline(update.tenantId(), update.entityId(), baseline);
            }
            log.debug("UEBA 基线回流 tenant={} entity={} metric={} mean={} stddev={}",
                    update.tenantId(), update.entityId(), update.metric(),
                    update.mean(), update.stddev());
        } catch (Exception e) {
            log.error("UEBA 基线回流处理失败 tenant={} entity={}: {}",
                    update.tenantId(), update.entityId(), e.getMessage(), e);
        }
    }

    private static Map<String, Object> pointOf(BaselineUpdate u) {
        Map<String, Object> point = new HashMap<>();
        point.put("entity_id", u.entityId());
        point.put("entity_type", u.entityType().getCode());
        point.put("metric", u.metric());
        point.put("mean", u.mean());
        point.put("stddev", u.stddev());
        point.put("sample_count", u.sampleCount());
        point.put("latest_value", u.latestValue());
        return point;
    }
}
