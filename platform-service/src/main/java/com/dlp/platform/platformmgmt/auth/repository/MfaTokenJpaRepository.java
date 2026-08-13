package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** MFA 待挑战令牌仓储。按 token 哈希全局查询。 */
public interface MfaTokenJpaRepository extends JpaRepository<MfaTokenEntity, String> {

    Optional<MfaTokenEntity> findByTokenHash(String tokenHash);
}
