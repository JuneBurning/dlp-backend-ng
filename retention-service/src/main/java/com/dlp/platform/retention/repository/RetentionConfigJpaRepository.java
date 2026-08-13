package com.dlp.platform.retention.repository;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 租户保留配置 JPA 仓库。tenantId 为主键——save 即按主键 upsert。
 */
public interface RetentionConfigJpaRepository extends JpaRepository<RetentionConfigEntity, String> {
}
