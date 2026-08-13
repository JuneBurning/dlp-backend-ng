package com.dlp.platform.common.tenant;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.CrossTenantAccessDeniedException;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.From;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Property 1: 租户隔离性（Req 13.1）。
 * 任意跨租户查询，断言返回结果集所有记录 tenantId 必等于请求上下文的 tenantId，无跨租户泄露。
 */
class TenantIsolationPropertyTest {

    /** 带租户标识的测试记录。 */
    record TenantRecord(String tenantId, String payload) {
    }

    private final InMemorySecurityAuditAlerter alerter = new InMemorySecurityAuditAlerter();
    private final TenantGuard guard = new TenantGuard(alerter);

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
        alerter.clear();
    }

    /**
     * 对任意记录集合与任意上下文租户，按上下文过滤后的结果集所有记录 tenantId 均等于上下文 tenantId。
     */
    @Property(tries = 200)
    void scopedQueryReturnsOnlyContextTenantRecords(
            @ForAll @From("contextTenant") String contextTenant,
            @ForAll @Size(max = 300) List<@From("record") TenantRecord> allRecords
    ) {
        // 1. 设置租户上下文
        TenantContextHolder.set(new TenantContext(contextTenant, UUID.randomUUID().toString()));

        // 2. 模拟数据访问层按当前上下文 tenantId 过滤（即 TenantGuard 强制注入的谓词）
        List<TenantRecord> result = allRecords.stream()
                .filter(r -> r.tenantId().equals(guard.currentTenantId()))
                .collect(Collectors.toList());

        // 3. Property 1：结果集所有记录 tenantId 必等于上下文 tenantId
        assertThat(result).allSatisfy(r -> assertThat(r.tenantId()).isEqualTo(contextTenant));

        // 4. 反证：结果集中不应包含任何其他租户的记录（仅当存在其他租户记录时才校验，空集合断言不合法）
        List<TenantRecord> excluded = allRecords.stream()
                .filter(r -> !r.tenantId().equals(contextTenant))
                .collect(Collectors.toList());
        if (!excluded.isEmpty()) {
            assertThat(result).doesNotContainAnyElementsOf(excluded);
        }
    }

    /**
     * 越权访问（记录 tenantId 与上下文不匹配）必被 TenantGuard 拒绝并生成安全审计告警（Req 13.2）。
     */
    @Property(tries = 100)
    void crossTenantAccessIsRejectedAndAlerted(
            @ForAll @From("contextTenant") String contextTenant,
            @ForAll @From("differentTenant") String targetTenant
    ) {
        alerter.clear();
        TenantContextHolder.set(new TenantContext(contextTenant, UUID.randomUUID().toString()));

        assertThatThrownBy(() -> guard.requireTenantMatch(targetTenant))
                .isInstanceOf(CrossTenantAccessDeniedException.class);
        assertThat(alerter.count()).isEqualTo(1);
    }

    @Provide
    Arbitrary<String> contextTenant() {
        return Arbitraries.of("t1", "t2", "t3", "t4", "t5");
    }

    @Provide
    Arbitrary<String> differentTenant() {
        // 任一非空租户标识
        return Arbitraries.strings().alpha().ofMinLength(2).ofMaxLength(8);
    }

    @Provide
    Arbitrary<TenantRecord> record() {
        Arbitrary<String> tenant = Arbitraries.of("t1", "t2", "t3", "t4", "t5", "rogue");
        Arbitrary<String> payload = Arbitraries.strings().alpha().ofLength(6);
        return tenant.flatMap(t -> payload.map(p -> new TenantRecord(t, p)));
    }

    @Test
    void missingContextIsRejected() {
        TenantContextHolder.clear();
        assertThatThrownBy(guard::currentTenantId)
                .isInstanceOf(com.dlp.platform.common.exception.TenantContextException.class);
    }
}
