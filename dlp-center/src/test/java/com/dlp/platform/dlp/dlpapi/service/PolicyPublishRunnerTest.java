package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyEntity;
import com.dlp.platform.dlp.dlpapi.repository.DlpPolicyJpaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link PolicyPublishRunner} 单元测试：mock 仓储 + DlpPolicyService + EventBus，
 * 验证仅发布 status=1 的已启用策略，且 topic/分区键/载荷正确。
 */
@ExtendWith(MockitoExtension.class)
class PolicyPublishRunnerTest {

    @Mock
    private DlpPolicyJpaRepository repo;
    @Mock
    private DlpPolicyService policyService;
    @Mock
    private EventBus eventBus;
    @Mock
    private ApplicationArguments args;

    @Test
    void run_publishesOnlyEnabledPolicies() {
        // 三条策略：两条 status=1（启用）、一条 status=0（禁用）、一条 status=null（跳过）
        DlpPolicyEntity e1 = entity("p1", "t1", 1);
        DlpPolicyEntity e2 = entity("p2", "t1", 1);
        DlpPolicyEntity disabled = entity("p3", "t1", 0);
        DlpPolicyEntity nullStatus = entity("p4", "t1", null);
        when(repo.findAll()).thenReturn(List.of(e1, e2, disabled, nullStatus));

        Policy p1 = policy("p1", "t1");
        Policy p2 = policy("p2", "t1");
        when(policyService.toBusPolicy(e1)).thenReturn(p1);
        when(policyService.toBusPolicy(e2)).thenReturn(p2);

        PolicyPublishRunner runner = new PolicyPublishRunner(repo, policyService, eventBus);
        runner.run(args);

        // 仅 2 次发布
        verify(eventBus, times(2)).publish(eq(Topics.POLICY_UPDATES), anyString(), anyString(), any());
        verify(eventBus).publish(Topics.POLICY_UPDATES, "t1", "p1", p1);
        verify(eventBus).publish(Topics.POLICY_UPDATES, "t1", "p2", p2);
        // 禁用/null 策略不被转换或发布
        verify(policyService, never()).toBusPolicy(disabled);
        verify(policyService, never()).toBusPolicy(nullStatus);
    }

    @Test
    void run_noEnabledPolicies_publishesNothing() {
        when(repo.findAll()).thenReturn(List.of(entity("p1", "t1", 0)));
        PolicyPublishRunner runner = new PolicyPublishRunner(repo, policyService, eventBus);
        runner.run(args);

        verify(eventBus, never()).publish(anyString(), anyString(), anyString(), any());
        verify(policyService, never()).toBusPolicy(any());
    }

    @Test
    void run_emptyRepo_publishesNothing() {
        when(repo.findAll()).thenReturn(List.of());
        PolicyPublishRunner runner = new PolicyPublishRunner(repo, policyService, eventBus);
        runner.run(args);
        verify(eventBus, never()).publish(anyString(), anyString(), anyString(), any());
    }

    @Test
    void run_capturesTenantIdAndKeyPerPolicy() {
        DlpPolicyEntity a = entity("pa", "tenant-a", 1);
        DlpPolicyEntity b = entity("pb", "tenant-b", 1);
        when(repo.findAll()).thenReturn(List.of(a, b));
        when(policyService.toBusPolicy(a)).thenReturn(policy("pa", "tenant-a"));
        when(policyService.toBusPolicy(b)).thenReturn(policy("pb", "tenant-b"));

        new PolicyPublishRunner(repo, policyService, eventBus).run(args);

        ArgumentCaptor<String> tenantCap = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> keyCap = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object> payloadCap = ArgumentCaptor.forClass(Object.class);
        verify(eventBus, times(2)).publish(eq(Topics.POLICY_UPDATES),
                tenantCap.capture(), keyCap.capture(), payloadCap.capture());

        assertThat(tenantCap.getAllValues()).containsExactly("tenant-a", "tenant-b");
        assertThat(keyCap.getAllValues()).containsExactly("pa", "pb");
    }

    // ---- helpers ----

    private DlpPolicyEntity entity(String id, String tenantId, Integer status) {
        DlpPolicyEntity e = new DlpPolicyEntity();
        e.setId(id);
        e.setTenantId(tenantId);
        e.setPolicyName("policy-" + id);
        e.setStatus(status);
        e.setPriority(60);
        e.setCurrentVersion(1);
        e.setEnabled(status != null && status == 1);
        e.setTriggerCount(0);
        e.setCreatedAt(Instant.now());
        e.setUpdatedAt(Instant.now());
        return e;
    }

    private Policy policy(String id, String tenantId) {
        return new Policy(id, tenantId,
                com.dlp.platform.common.enums.Channel.FILE, "{\"keywords\":[\"x\"]}",
                1, com.dlp.platform.common.enums.PolicyStatus.PUBLISHED);
    }
}
