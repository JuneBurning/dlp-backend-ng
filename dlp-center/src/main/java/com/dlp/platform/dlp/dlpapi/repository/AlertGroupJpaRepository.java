package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlertGroupJpaRepository extends JpaRepository<AlertGroupEntity, String> {
    List<AlertGroupEntity> findByTenantId(String tenantId);
}
