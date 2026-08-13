package com.dlp.platform.compliance.report.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 报表历史 JPA 仓库。 */
public interface ReportHistoryJpaRepository extends JpaRepository<ReportHistoryEntity, String> {

    List<ReportHistoryEntity> findByTenantId(String tenantId);

    Page<ReportHistoryEntity> findByTenantId(String tenantId, Pageable pageable);

    Page<ReportHistoryEntity> findByTenantIdAndCategory(String tenantId, String category, Pageable pageable);
}
