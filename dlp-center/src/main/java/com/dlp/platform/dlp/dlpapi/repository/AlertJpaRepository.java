package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertJpaRepository extends JpaRepository<AlertEntity, String> {
    List<AlertEntity> findByTenantId(String tenantId);

    List<AlertEntity> findByTenantIdAndAssignee(String tenantId, String assignee);

    List<AlertEntity> findByTenantIdAndGroupId(String tenantId, String groupId);

    long countByTenantId(String tenantId);

    long countByTenantIdAndStatus(String tenantId, String status);
}
