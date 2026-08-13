package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 审计日志仓储（按 tenantId 隔离，过滤在 service 层完成，对齐 PlatformStore 风格）。 */
public interface AuditLogJpaRepository extends JpaRepository<AuditLogEntity, String> {

    List<AuditLogEntity> findByTenantId(String tenantId);
}
