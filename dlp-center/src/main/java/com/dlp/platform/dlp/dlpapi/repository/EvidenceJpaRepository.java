package com.dlp.platform.dlp.dlpapi.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EvidenceJpaRepository extends JpaRepository<EvidenceEntity, String> {
    List<EvidenceEntity> findByTenantId(String tenantId);
}
