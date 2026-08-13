package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** 角色仓储（带 tenantId 隔离谓词，Req 13.1）。 */
public interface RoleJpaRepository extends JpaRepository<RoleEntity, String> {

    List<RoleEntity> findByTenantId(String tenantId);

    Optional<RoleEntity> findByIdAndTenantId(String id, String tenantId);
}
