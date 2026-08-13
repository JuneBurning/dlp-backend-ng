package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertJpaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 告警时序回填器：桥接 dlp_alerts（分析师队列，PostgreSQL）→ TimeSeriesStore（ClickHouse 抽象）。
 *
 * <p>设计意图：检测告警由 stream-processor 经 EventBus(ALERT_EVENTS) → {@code TimeSeriesBuilder}
 * 实时写入 TimeSeriesStore（生产 Kafka→Flink→ClickHouse 真路径）。但在 dev/测试或
 * stream 未运行时，dlp_alerts 由种子/手工写入而 TimeSeriesStore 为空，导致仪表盘走 TimeSeriesStore
 * 后无数据。本组件在仪表盘读取前确保"alerts"序列非空：
 * <ul>
 *   <li>启动时回填 t-default（种子租户），best-effort（CH 不可用不阻断启动）；</li>
 *   <li>每次仪表盘调用前按当前租户懒回填（仅当该租户序列为 0）。</li>
 * </ul>
 * 生产环境 stream 持续写入时 count>0，回填为 no-op。
 */
@Component
public class TimeSeriesAlertBackfiller implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TimeSeriesAlertBackfiller.class);
    private static final String SERIES = "alerts";
    private static final String DEFAULT_TENANT = "t-default";

    private final TimeSeriesStore timeSeriesStore;
    private final AlertJpaRepository alertRepo;

    public TimeSeriesAlertBackfiller(TimeSeriesStore timeSeriesStore, AlertJpaRepository alertRepo) {
        this.timeSeriesStore = timeSeriesStore;
        this.alertRepo = alertRepo;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            ensurePopulated(DEFAULT_TENANT);
        } catch (Exception e) {
            log.warn("启动回填 t-default alerts 时序失败（中间件不可用？仪表盘将按空序列返回）: {}", e.getMessage());
        }
    }

    /** 若该租户 alerts 序列为空，从 dlp_alerts 回填（幂等）。 */
    public void ensurePopulated(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return;
        }
        try {
            if (timeSeriesStore.count(tenantId, SERIES) > 0) {
                return;
            }
            List<AlertEntity> alerts = alertRepo.findByTenantId(tenantId);
            if (alerts.isEmpty()) {
                return;
            }
            for (AlertEntity a : alerts) {
                Map<String, Object> point = new LinkedHashMap<>();
                point.put("alertId", a.getId());
                point.put("ruleId", a.getRuleId() == null ? "" : a.getRuleId());
                point.put("severity", a.getSeverity() == null ? "medium" : a.getSeverity());
                point.put("domain", a.getSource() == null ? "" : a.getSource());
                Instant ts = a.getTime() != null ? a.getTime() : (a.getCreatedAt() != null ? a.getCreatedAt() : Instant.now());
                timeSeriesStore.write(tenantId, SERIES, point, ts);
            }
            log.info("回填 alerts 时序 tenantId={} count={}", tenantId, alerts.size());
        } catch (Exception e) {
            log.warn("回填 alerts 时序失败 tenantId={}: {}", tenantId, e.getMessage());
        }
    }
}
