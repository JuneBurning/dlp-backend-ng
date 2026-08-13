package com.dlp.platform.compliance.report.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 报表模板 JPA 仓库。 */
public interface ReportTemplateJpaRepository extends JpaRepository<ReportTemplateEntity, String> {

    List<ReportTemplateEntity> findByTenantId(String tenantId);

    List<ReportTemplateEntity> findByTenantIdAndCategory(String tenantId, String category);
}
