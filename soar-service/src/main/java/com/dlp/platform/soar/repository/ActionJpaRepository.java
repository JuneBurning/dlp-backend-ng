package com.dlp.platform.soar.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ActionJpaRepository extends JpaRepository<ActionEntity, String> {
    Optional<ActionEntity> findByTenantIdAndActionId(String tenantId, String actionId);
}
