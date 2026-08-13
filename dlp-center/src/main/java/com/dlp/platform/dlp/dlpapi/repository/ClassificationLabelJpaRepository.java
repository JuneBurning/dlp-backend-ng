package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClassificationLabelJpaRepository extends JpaRepository<ClassificationLabelEntity, String> {
    List<ClassificationLabelEntity> findByTenantId(String tenantId);
}
