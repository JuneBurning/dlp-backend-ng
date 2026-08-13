package com.dlp.platform.platformmgmt.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Refresh token 仓储。refresh token 自标识（哈希），全局查询。 */
public interface RefreshTokenJpaRepository extends JpaRepository<RefreshTokenEntity, String> {

    Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);
}
