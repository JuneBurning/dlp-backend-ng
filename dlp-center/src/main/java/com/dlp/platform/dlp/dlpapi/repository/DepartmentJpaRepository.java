package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 部门仓储。按 tenantId 隔离。 */
public interface DepartmentJpaRepository extends JpaRepository<DepartmentEntity, String> {
    List<DepartmentEntity> findByTenantId(String tenantId);
}
