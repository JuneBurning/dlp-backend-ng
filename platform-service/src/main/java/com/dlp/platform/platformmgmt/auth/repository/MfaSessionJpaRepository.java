package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** MFA 会话仓储。 */
public interface MfaSessionJpaRepository extends JpaRepository<MfaSessionEntity, String> {

    /** 按 (tenantId, userId) 查当前 MFA 会话（每用户至多一个有效会话）。 */
    Optional<MfaSessionEntity> findByTenantIdAndUserId(String tenantId, String userId);

    /** 重新签发前清空旧会话。返回删除行数。 */
    long deleteByTenantIdAndUserId(String tenantId, String userId);
}
