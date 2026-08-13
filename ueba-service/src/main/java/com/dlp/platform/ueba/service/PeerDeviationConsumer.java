package com.dlp.platform.ueba.service;

import com.dlp.platform.common.model.PeerDeviationUpdate;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.storage.Topics;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * UEBA 同类群体偏离消费者（design.md §3.6 同类群组支柱）。
 *
 * <p>消费 flink-jobs 经 {@code ueba-peer-deviations} 产出的 {@link PeerDeviationUpdate}：
 * 写 {@link TimeSeriesStore} 群体偏离时序（series=ueba.peer_deviation.&lt;type&gt;，含 metric/z/cohort_mean），
 * 供实体画像偏离视图与趋势分析。
 */
@Component
public class PeerDeviationConsumer {

    private static final Logger log = LoggerFactory.getLogger(PeerDeviationConsumer.class);

    private final EventBus eventBus;
    private final TimeSeriesStore timeSeriesStore;

    public PeerDeviationConsumer(EventBus eventBus, TimeSeriesStore timeSeriesStore) {
        this.eventBus = eventBus;
        this.timeSeriesStore = timeSeriesStore;
    }

    @PostConstruct
    public void subscribe() {
        eventBus.subscribe(Topics.UEBA_PEER_DEVIATIONS, this::onMessage);
    }

    private void onMessage(EventBusMessage message) {
        if (!(message.payload() instanceof PeerDeviationUpdate update)) {
            return;
        }
        try {
            timeSeriesStore.write(update.tenantId(),
                    "ueba.peer_deviation." + update.entityType().getCode(),
                    pointOf(update), update.windowEnd());
            log.debug("UEBA 群体偏离回流 tenant={} entity={} metric={} z={}",
                    update.tenantId(), update.entityId(), update.metric(), update.z());
        } catch (Exception e) {
            log.error("UEBA 群体偏离处理失败 tenant={} entity={}: {}",
                    update.tenantId(), update.entityId(), e.getMessage(), e);
        }
    }

    private static Map<String, Object> pointOf(PeerDeviationUpdate u) {
        Map<String, Object> point = new HashMap<>();
        point.put("entity_id", u.entityId());
        point.put("entity_type", u.entityType().getCode());
        point.put("metric", u.metric());
        point.put("cohort_mean", u.cohortMean());
        point.put("cohort_stddev", u.cohortStddev());
        point.put("entity_value", u.entityValue());
        point.put("z", u.z());
        return point;
    }
}
