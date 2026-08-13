package com.dlp.platform.dlp.dlpapi.repository;

import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** DLP 策略仓储。按 tenantId 隔离查询（design.md §6.4）。 */
public interface DlpPolicyJpaRepository extends JpaRepository<DlpPolicyEntity, String> {
    List<DlpPolicyEntity> findByTenantId(String tenantId);
}
