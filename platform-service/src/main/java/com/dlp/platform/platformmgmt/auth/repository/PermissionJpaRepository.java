package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

/** 权限仓储。权限码为主键。 */
public interface PermissionJpaRepository extends JpaRepository<PermissionEntity, String> {

    /** 按权限码集合批量查（角色创建/更新时校验码存在用）。 */
    List<PermissionEntity> findByCodeIn(Collection<String> codes);
}
