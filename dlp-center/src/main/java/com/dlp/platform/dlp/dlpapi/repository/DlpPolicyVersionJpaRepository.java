package com.dlp.platform.dlp.dlpapi.repository;

import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyVersionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** DLP 策略版本仓储。 */
public interface DlpPolicyVersionJpaRepository extends JpaRepository<DlpPolicyVersionEntity, String> {
    List<DlpPolicyVersionEntity> findByPolicyId(String policyId);
}
