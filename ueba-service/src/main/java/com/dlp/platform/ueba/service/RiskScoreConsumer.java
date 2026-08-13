package com.dlp.platform.ueba.service;

import com.dlp.platform.common.model.EntityRiskScoreUpdate;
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
 * UEBA 在线风险评分消费者（design.md §3.6 风险模型支柱）。
 *
 * <p>消费 flink-jobs 经 {@code ueba-risk-scores} 产出的 {@link EntityRiskScoreUpdate}：
 * 更新 {@link EntityStore} 实体 riskScore（Nebula ueba_profile）+ 写 {@link TimeSeriesStore} 风险时序。
 * 使 {@link UebaService#scoreEntity} 由在线滚动风险引擎驱动（非种子静态分）。
 */
@Component
public class RiskScoreConsumer {

    private static final Logger log = LoggerFactory.getLogger(RiskScoreConsumer.class);

    private final EventBus eventBus;
    private final EntityStore entityStore;
    private final TimeSeriesStore timeSeriesStore;

    public RiskScoreConsumer(EventBus eventBus, EntityStore entityStore, TimeSeriesStore timeSeriesStore) {
        this.eventBus = eventBus;
        this.entityStore = entityStore;
        this.timeSeriesStore = timeSeriesStore;
    }

    @PostConstruct
    public void subscribe() {
        eventBus.subscribe(Topics.UEBA_RISK_SCORES, this::onMessage);
    }

    private void onMessage(EventBusMessage message) {
        if (!(message.payload() instanceof EntityRiskScoreUpdate update)) {
            return;
        }
        try {
            double score = Math.max(0, Math.min(100, update.riskScore()));
            entityStore.updateRiskScore(update.tenantId(), update.entityId(), score);
            timeSeriesStore.write(update.tenantId(),
                    "ueba.risk_score." + update.entityType().getCode(),
                    pointOf(update, score), update.computedAt());
            log.info("UEBA 风险评分更新 tenant={} entity={} score={}",
                    update.tenantId(), update.entityId(), score);
        } catch (Exception e) {
            log.error("UEBA 风险评分处理失败 tenant={} entity={}: {}",
                    update.tenantId(), update.entityId(), e.getMessage(), e);
        }
    }

    private static Map<String, Object> pointOf(EntityRiskScoreUpdate u, double score) {
        Map<String, Object> point = new HashMap<>();
        point.put("entity_id", u.entityId());
        point.put("entity_type", u.entityType().getCode());
        point.put("risk_score", score);
        return point;
    }
}
