package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ScanFindingJpaRepository extends JpaRepository<ScanFindingEntity, String> {
    List<ScanFindingEntity> findByTaskId(String taskId);
    List<ScanFindingEntity> findByTenantId(String tenantId);
}
