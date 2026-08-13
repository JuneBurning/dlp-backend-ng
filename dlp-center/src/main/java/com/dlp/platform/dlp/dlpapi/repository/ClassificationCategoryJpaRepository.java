package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClassificationCategoryJpaRepository extends JpaRepository<ClassificationCategoryEntity, String> {
    List<ClassificationCategoryEntity> findByTenantId(String tenantId);
}
