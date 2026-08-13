package com.dlp.platform.ingest.registry;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AgentJpaRepository extends JpaRepository<AgentEntity, String> {

    List<AgentEntity> findByTenantId(String tenantId);

    Optional<AgentEntity> findByAgentId(String agentId);

    Optional<AgentEntity> findByTokenHash(String tokenHash);
}
