package com.dlp.platform.common.tenant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存版安全审计告警器。记录到内存列表，作为默认兜底实现（无中间件环境与测试用）。
 * 由 PlatformCommonAutoConfiguration 作为 @Bean 注册（带 @ConditionalOnMissingBean，允许真实实现覆盖）。
 */
public class InMemorySecurityAuditAlerter implements SecurityAuditAlerter {

    private static final Logger log = LoggerFactory.getLogger(InMemorySecurityAuditAlerter.class);

    private final List<SecurityAuditAlert> alerts = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<String, Long> counts = new ConcurrentHashMap<>();

    @Override
    public void alertCrossTenantAccess(String contextTenantId, String targetTenantId, String requestId, String reason) {
        SecurityAuditAlert alert = new SecurityAuditAlert(contextTenantId, targetTenantId, requestId, Instant.now(), reason);
        alerts.add(alert);
        counts.merge("cross-tenant", 1L, Long::sum);
        log.warn("安全审计告警：越权访问 context={}, target={}, requestId={}, reason={}",
                contextTenantId, targetTenantId, requestId, reason);
    }

    @Override
    public void alertPersistenceFailure(String tenantId, String entityId, String reason) {
        SecurityAuditAlert alert = new SecurityAuditAlert(tenantId, null, null, Instant.now(),
                "持久化失败：entityId=" + entityId + "，原因=" + reason);
        alerts.add(alert);
        counts.merge("persistence-failure", 1L, Long::sum);
        log.warn("安全审计告警：持久化失败 tenantId={}, entityId={}, reason={}", tenantId, entityId, reason);
    }

    @Override
    public long count() {
        return alerts.size();
    }

    public List<SecurityAuditAlert> all() {
        return List.copyOf(alerts);
    }

    public void clear() {
        alerts.clear();
        counts.clear();
    }
}
