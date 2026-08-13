package com.dlp.platform.policy.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 策略 JPA 仓储。所有查询强制带 tenantId 谓词（Req 13.1 数据访问层隔离）。
 */
public interface PolicyJpaRepository extends JpaRepository<PolicyEntity, String> {

    Optional<PolicyEntity> findByPolicyIdAndTenantId(String policyId, String tenantId);

    List<PolicyEntity> findByTenantId(String tenantId);
}
