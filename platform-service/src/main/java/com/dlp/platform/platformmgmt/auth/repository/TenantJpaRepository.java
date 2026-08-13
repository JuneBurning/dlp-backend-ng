package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** 租户仓储。租户管理为平台级（超管）操作，不按 tenantId 隔离。 */
public interface TenantJpaRepository extends JpaRepository<TenantEntity, String> {

    /** 按父租户查子租户（组装树形）。 */
    List<TenantEntity> findByParentId(String parentId);

    boolean existsByName(String name);
}
