package com.dlp.platform.policy.repository;

import com.dlp.platform.common.model.Policy;

import java.util.List;
import java.util.Optional;

/**
 * 策略存储接口（领域层）。所有方法以 tenantId 为隔离谓词（Req 13.1）。
 * 抽象接缝：JPA 实现为默认兜底，测试可用内存实现。
 */
public interface PolicyStore {

    /** 保存（新增或更新）策略。 */
    Policy save(Policy policy);

    /** 按 tenantId + policyId 查询。 */
    Optional<Policy> findById(String tenantId, String policyId);

    /** 列出某租户全部策略。 */
    List<Policy> findByTenant(String tenantId);
}
