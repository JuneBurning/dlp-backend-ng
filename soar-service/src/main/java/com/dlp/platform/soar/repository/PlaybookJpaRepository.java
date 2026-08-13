package com.dlp.platform.soar.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PlaybookJpaRepository extends JpaRepository<PlaybookEntity, String> {
    Optional<PlaybookEntity> findByTenantIdAndPlaybookId(String tenantId, String playbookId);
}
