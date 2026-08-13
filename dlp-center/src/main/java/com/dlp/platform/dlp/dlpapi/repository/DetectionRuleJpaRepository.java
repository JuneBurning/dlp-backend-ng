package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DetectionRuleJpaRepository extends JpaRepository<DetectionRuleEntity, String> {
    List<DetectionRuleEntity> findByTenantId(String tenantId);
}
