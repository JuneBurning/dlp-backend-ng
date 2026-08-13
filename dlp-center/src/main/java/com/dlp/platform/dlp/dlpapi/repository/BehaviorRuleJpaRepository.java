package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BehaviorRuleJpaRepository extends JpaRepository<BehaviorRuleEntity, String> {
    List<BehaviorRuleEntity> findByTenantId(String tenantId);
}
