package com.dlp.platform.common.storage;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.model.Alert;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存版告警存储。默认兜底实现（无 ES/ClickHouse 环境与测试用）。按 tenantId 隔离。
 */
public class InMemoryAlertStore implements AlertStore {

    private static final Logger log = LoggerFactory.getLogger(InMemoryAlertStore.class);

    private final List<Alert> alerts = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<String, Alert> byId = new ConcurrentHashMap<>();

    @Override
    public void persist(Alert alert) {
        TenantIdValidator.requireNonBlank(alert.tenantId());
        alerts.add(alert);
        byId.put(key(alert.tenantId(), alert.alertId()), alert);
        log.debug("持久化告警 tenantId={} alertId={} ruleId={}", alert.tenantId(), alert.alertId(), alert.ruleId());
    }

    @Override
    public Page<Alert> search(String tenantId, AlertQuery query, PageRequest page) {
        List<Alert> filtered = alerts.stream()
                .filter(a -> a.tenantId().equals(tenantId))
                .filter(a -> query.domain() == null || query.domain().isBlank() || query.domain().equals(a.domain()))
                .filter(a -> query.severity() == null || a.severity() == query.severity())
                .filter(a -> query.status() == null || a.status() == query.status())
                .filter(a -> query.ruleId() == null || query.ruleId().isBlank() || a.ruleId().equals(query.ruleId()))
                .sorted(Comparator.comparing(Alert::alertId))
                .toList();
        long total = filtered.size();
        List<Alert> pageData = filtered.stream().skip(page.offset()).limit(page.getSize()).toList();
        return Page.of(pageData, total, page);
    }

    @Override
    public Optional<Alert> findById(String tenantId, String alertId) {
        return Optional.ofNullable(byId.get(key(tenantId, alertId)));
    }

    @Override
    public List<Alert> findByIds(String tenantId, List<String> alertIds) {
        return alertIds.stream()
                .map(id -> byId.get(key(tenantId, id)))
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    @Override
    public boolean updateStatus(String tenantId, String alertId, AlertStatus newStatus) {
        Alert existing = byId.get(key(tenantId, alertId));
        if (existing == null) {
            return false;
        }
        Alert updated = new Alert(existing.alertId(), existing.tenantId(), existing.ruleId(),
                existing.severity(), existing.riskScore(), existing.relatedEventIds(), newStatus, existing.domain());
        // 替换列表中的旧实例
        for (int i = 0; i < alerts.size(); i++) {
            if (alerts.get(i).alertId().equals(alertId) && alerts.get(i).tenantId().equals(tenantId)) {
                alerts.set(i, updated);
                break;
            }
        }
        byId.put(key(tenantId, alertId), updated);
        return true;
    }

    public long count(String tenantId) {
        return alerts.stream().filter(a -> a.tenantId().equals(tenantId)).count();
    }

    public void clear() {
        alerts.clear();
        byId.clear();
    }

    private static String key(String tenantId, String alertId) {
        return tenantId + ":" + alertId;
    }
}
