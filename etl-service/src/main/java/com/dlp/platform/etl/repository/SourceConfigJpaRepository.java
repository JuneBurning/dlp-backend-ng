package com.dlp.platform.etl.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 源配置 JPA 仓库。id（tenantId|sourceType）为主键，save 即按主键 upsert。 */
public interface SourceConfigJpaRepository extends JpaRepository<SourceConfigEntity, String> {

    List<SourceConfigEntity> findByTenantId(String tenantId);
}
