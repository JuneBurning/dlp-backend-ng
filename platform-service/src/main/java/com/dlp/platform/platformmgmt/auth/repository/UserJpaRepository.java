package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 用户仓储。username 全局唯一（登录仅凭 username）；其余查询带 tenantId 隔离谓词（Req 13.1）。
 */
public interface UserJpaRepository extends JpaRepository<UserEntity, String> {

    /** 登录用：按 username 查（全局唯一）。 */
    Optional<UserEntity> findByUsername(String username);

    boolean existsByUsername(String username);

    List<UserEntity> findByTenantId(String tenantId);
}
