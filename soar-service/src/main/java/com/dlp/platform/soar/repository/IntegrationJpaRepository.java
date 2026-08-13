package com.dlp.platform.soar.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface IntegrationJpaRepository extends JpaRepository<IntegrationEntity, String> {
    Optional<IntegrationEntity> findByTenantIdAndIntegrationId(String tenantId, String integrationId);
}
