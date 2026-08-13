package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AppControlPolicyJpaRepository extends JpaRepository<AppControlPolicyEntity, String> {
    List<AppControlPolicyEntity> findByTenantId(String tenantId);
}
