package com.dlp.platform.soar.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PlaybookRunJpaRepository extends JpaRepository<PlaybookRunEntity, String> {
    Optional<PlaybookRunEntity> findByTenantIdAndJobId(String tenantId, String jobId);

    List<PlaybookRunEntity> findByTenantId(String tenantId);

    /** 按幂等键查已有 job（trigger 幂等）。 */
    Optional<PlaybookRunEntity> findByTenantIdAndPlaybookIdAndIncidentId(String tenantId, String playbookId, String incidentId);
}
