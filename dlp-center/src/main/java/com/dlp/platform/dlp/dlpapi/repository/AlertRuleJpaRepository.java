package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertRuleJpaRepository extends JpaRepository<AlertRuleEntity, String> {
    List<AlertRuleEntity> findByTenantId(String tenantId);
}
