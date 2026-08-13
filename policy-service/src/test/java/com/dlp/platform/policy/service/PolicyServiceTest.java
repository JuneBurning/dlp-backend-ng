package com.dlp.platform.policy.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.PolicyStatus;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.detection.PolicyRuleMatcher;
import com.dlp.platform.common.model.Policy;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.policy.api.CreatePolicyRequest;
import com.dlp.platform.policy.api.PublishAck;
import com.dlp.platform.policy.api.SimulateRequest;
import com.dlp.platform.policy.config.PolicyProperties;
import com.dlp.platform.policy.domain.SimulationResult;
import com.dlp.platform.policy.repository.PolicyStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 策略服务单元测试（Req 2.1–2.7 的边界与错误分支）。使用内存 PolicyStore，无 Spring 上下文。
 */
class PolicyServiceTest {

    private static final String TENANT = "t1";
    private static final String OTHER = "t2";

    private InMemoryPolicyStore store;
    private InMemoryEventBus eventBus;
    private ObjectMapper objectMapper;
    private TenantGuard tenantGuard;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        store = new InMemoryPolicyStore();
        eventBus = new InMemoryEventBus();
        objectMapper = new ObjectMapper();
        tenantGuard = new TenantGuard(new InMemorySecurityAuditAlerter());
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private PolicyProperties props(int maxBytes, int maxSamples) {
        return new PolicyProperties(maxBytes, maxSamples, 30);
    }

    private PolicyService service() {
        return service(props(1_048_576, 10000));
    }

    private PolicyService service(PolicyProperties props) {
        return new PolicyService(store, eventBus, objectMapper, tenantGuard, props, new PolicyRuleMatcher(objectMapper));
    }

    private Policy create(PolicyService svc, String ruleSpec) {
        return svc.createPolicy(new CreatePolicyRequest("email", ruleSpec));
    }

    @Test
    void createPolicy_success_returnsDraftVersion1() {
        PolicyService svc = service();
        Policy p = create(svc, "{\"keywords\":[\"secret\"]}");
        assertThat(p.version()).isEqualTo(1);
        assertThat(p.status()).isEqualTo(PolicyStatus.DRAFT);
        assertThat(p.tenantId()).isEqualTo(TENANT);
    }

    @Test
    void createPolicy_oversizeRuleSpec_rejected() {
        PolicyService svc = service(props(100, 10000));
        String big = "{\"data\":\"" + "x".repeat(200) + "\"}";
        assertThatThrownBy(() -> create(svc, big))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.PARAMETER_OUT_OF_RANGE);
    }

    @Test
    void createPolicy_invalidJson_rejected() {
        PolicyService svc = service();
        assertThatThrownBy(() -> create(svc, "not-a-json{"))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void createPolicy_unknownChannel_rejected() {
        PolicyService svc = service();
        assertThatThrownBy(() -> svc.createPolicy(new CreatePolicyRequest("foo", "{}")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void simulate_matchesKeywordsPerEvent() {
        PolicyService svc = service();
        Policy p = create(svc, "{\"keywords\":[\"secret\"]}");
        SimulationResult result = svc.simulate(p.policyId(), new SimulateRequest(List.of(
                Map.of("eventId", "e1", "filePath", "/secret.doc"),
                Map.of("eventId", "e2", "data", "public.txt")
        )));
        assertThat(result.totalSamples()).isEqualTo(2);
        assertThat(result.hitCount()).isEqualTo(1);
        assertThat(result.hits()).extracting("eventId", "hit")
                .containsExactly(tuple("e1", true), tuple("e2", false));
    }

    @Test
    void simulate_matchesFieldValue() {
        PolicyService svc = service();
        Policy p = svc.createPolicy(new CreatePolicyRequest("network", "{\"field\":\"level\",\"value\":\"critical\"}"));
        SimulationResult result = svc.simulate(p.policyId(), new SimulateRequest(List.of(
                Map.of("eventId", "e1", "level", "critical"),
                Map.of("eventId", "e2", "level", "low")
        )));
        assertThat(result.hitCount()).isEqualTo(1);
        assertThat(result.hits().get(0).hit()).isTrue();
        assertThat(result.hits().get(1).hit()).isFalse();
    }

    @Test
    void simulate_tooManySamples_rejected() {
        PolicyService svc = service(props(1_048_576, 3));
        Policy p = create(svc, "{\"keywords\":[\"x\"]}");
        assertThatThrownBy(() -> svc.simulate(p.policyId(),
                new SimulateRequest(List.of(Map.of("eventId", "e1"), Map.of("eventId", "e2"),
                        Map.of("eventId", "e3"), Map.of("eventId", "e4")))))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.PARAMETER_OUT_OF_RANGE);
    }

    @Test
    void simulate_policyNotFound_rejected() {
        PolicyService svc = service();
        assertThatThrownBy(() -> svc.simulate("unknown", new SimulateRequest(List.of(Map.of("eventId", "e1")))))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void publishPolicy_draftToPublished_emitsEvent() {
        PolicyService svc = service();
        Policy p = create(svc, "{\"keywords\":[\"secret\"]}");
        PublishAck ack = svc.publishPolicy(p.policyId());
        assertThat(ack.version()).isEqualTo(1);
        assertThat(ack.status()).isEqualTo("published");

        Policy stored = svc.getPolicy(p.policyId());
        assertThat(stored.status()).isEqualTo(PolicyStatus.PUBLISHED);

        List<EventBusMessage> messages = eventBus.history(PolicyService.POLICY_UPDATES_TOPIC);
        assertThat(messages).hasSize(1);
        assertThat(((Policy) messages.get(0).payload()).policyId()).isEqualTo(p.policyId());
    }

    @Test
    void publishPolicy_republishBumpsVersion() {
        PolicyService svc = service();
        Policy p = create(svc, "{\"keywords\":[\"secret\"]}");
        assertThat(svc.publishPolicy(p.policyId()).version()).isEqualTo(1);
        assertThat(svc.publishPolicy(p.policyId()).version()).isEqualTo(2);
        assertThat(svc.publishPolicy(p.policyId()).version()).isEqualTo(3);
    }

    @Test
    void publishPolicy_disabled_rejected() {
        PolicyService svc = service();
        Policy p = create(svc, "{\"keywords\":[\"secret\"]}");
        // 直接置为 disabled（模拟运维禁用）
        store.save(new Policy(p.policyId(), TENANT, p.channel(), p.ruleSpec(), p.version(), PolicyStatus.DISABLED));
        assertThatThrownBy(() -> svc.publishPolicy(p.policyId()))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.STATE_TRANSITION_ILLEGAL);
        // 状态保持不变
        assertThat(svc.getPolicy(p.policyId()).status()).isEqualTo(PolicyStatus.DISABLED);
    }

    @Test
    void publishPolicy_policyNotFound_rejected() {
        PolicyService svc = service();
        assertThatThrownBy(() -> svc.publishPolicy("unknown")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void getPolicy_crossTenant_isolated() {
        PolicyService svc = service();
        Policy p = create(svc, "{\"keywords\":[\"secret\"]}");
        // 切换到 OTHER 租户上下文，无法访问 TENANT 的策略
        TenantContextHolder.set(new TenantContext(OTHER, UUID.randomUUID().toString()));
        assertThatThrownBy(() -> svc.getPolicy(p.policyId())).isInstanceOf(NotFoundException.class);
    }

    // org.assertj.core.api.Assertions.tuple
    private static org.assertj.core.groups.Tuple tuple(Object... values) {
        return org.assertj.core.api.Assertions.tuple(values);
    }

    /** 内存版 PolicyStore（测试用）。强制 tenantId 隔离谓词。 */
    static final class InMemoryPolicyStore implements PolicyStore {
        private final java.util.Map<String, Policy> byId = new ConcurrentHashMap<>();

        @Override
        public Policy save(Policy policy) {
            byId.put(policy.policyId(), policy);
            return policy;
        }

        @Override
        public Optional<Policy> findById(String tenantId, String policyId) {
            return Optional.ofNullable(byId.get(policyId)).filter(p -> p.tenantId().equals(tenantId));
        }

        @Override
        public List<Policy> findByTenant(String tenantId) {
            return byId.values().stream().filter(p -> p.tenantId().equals(tenantId)).toList();
        }
    }
}
