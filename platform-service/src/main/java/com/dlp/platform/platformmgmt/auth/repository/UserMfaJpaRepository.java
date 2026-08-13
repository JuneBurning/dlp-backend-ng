package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** 用户 MFA 凭据仓储。按 userId 全局唯一查询。 */
public interface UserMfaJpaRepository extends JpaRepository<UserMfaEntity, String> {

    Optional<UserMfaEntity> findByUserId(String userId);

    Optional<UserMfaEntity> findByUserIdAndEnabledTrue(String userId);
}
