package com.dlp.platform.policy.repository;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.enums.PolicyStatus;
import com.dlp.platform.common.model.Policy;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 基于 JPA 的策略存储默认实现（dev/test 用 H2，prod 用 PostgreSQL）。
 * 在 Entity 与领域 record Policy 之间转换；保持 tenantId 隔离谓词。
 */
@Component
public class JpaPolicyStore implements PolicyStore {

    private final PolicyJpaRepository repository;

    public JpaPolicyStore(PolicyJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Policy save(Policy policy) {
        PolicyEntity entity = repository.findById(policy.policyId()).orElseGet(PolicyEntity::new);
        Instant now = Instant.now();
        entity.setPolicyId(policy.policyId());
        entity.setTenantId(policy.tenantId());
        entity.setChannel(policy.channel().getCode());
        entity.setRuleSpec(policy.ruleSpec());
        entity.setVersion(policy.version());
        entity.setStatus(policy.status().getCode());
        if (entity.getCreatedAt() == null) {
            entity.setCreatedAt(now);
        }
        entity.setUpdatedAt(now);
        repository.save(entity);
        return policy;
    }

    @Override
    public Optional<Policy> findById(String tenantId, String policyId) {
        return repository.findByPolicyIdAndTenantId(policyId, tenantId).map(JpaPolicyStore::toDomain);
    }

    @Override
    public List<Policy> findByTenant(String tenantId) {
        return repository.findByTenantId(tenantId).stream().map(JpaPolicyStore::toDomain).toList();
    }

    private static Policy toDomain(PolicyEntity e) {
        return new Policy(
                e.getPolicyId(),
                e.getTenantId(),
                Channel.fromCode(e.getChannel()),
                e.getRuleSpec(),
                e.getVersion(),
                PolicyStatus.fromCode(e.getStatus())
        );
    }

    /** 生成新策略 ID（供服务层使用）。 */
    public static String newPolicyId() {
        return UUID.randomUUID().toString();
    }
}
