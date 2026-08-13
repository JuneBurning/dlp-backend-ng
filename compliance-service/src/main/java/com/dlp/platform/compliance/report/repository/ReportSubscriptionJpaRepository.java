package com.dlp.platform.compliance.report.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 报表订阅 JPA 仓库。 */
public interface ReportSubscriptionJpaRepository extends JpaRepository<ReportSubscriptionEntity, String> {

    List<ReportSubscriptionEntity> findByTenantId(String tenantId);

    /** 调度器扫启用订阅。 */
    List<ReportSubscriptionEntity> findByEnabledTrue();
}
