package com.dlp.platform.zerotrust.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SegmentJpaRepository extends JpaRepository<SegmentEntity, String> {
    List<SegmentEntity> findByTenantId(String tenantId);
}
