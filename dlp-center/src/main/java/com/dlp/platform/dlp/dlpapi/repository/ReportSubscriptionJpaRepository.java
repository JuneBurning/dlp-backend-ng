package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 报表订阅仓储。 */
public interface ReportSubscriptionJpaRepository extends JpaRepository<ReportSubscriptionEntity, String> {
    List<ReportSubscriptionEntity> findByTenantId(String tenantId);
}
