package com.dlp.platform.etl.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** ETL 运行历史 JPA 仓库。 */
public interface EtlRunJpaRepository extends JpaRepository<EtlRunEntity, String> {

    List<EtlRunEntity> findByTenantId(String tenantId);
}
