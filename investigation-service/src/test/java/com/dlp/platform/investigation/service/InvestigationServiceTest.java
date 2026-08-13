package com.dlp.platform.investigation.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.exception.BusinessRuleException;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.PlatformException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryGraphStore;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.investigation.api.CollectEvidenceRequest;
import com.dlp.platform.investigation.api.EvidenceBundle;
import com.dlp.platform.investigation.api.HuntRequest;
import com.dlp.platform.investigation.api.HuntResult;
import com.dlp.platform.investigation.api.IntegrityResponse;
import com.dlp.platform.investigation.api.IocExpandRequest;
import com.dlp.platform.investigation.api.IocExpansion;
import com.dlp.platform.investigation.api.SearchRequest;
import com.dlp.platform.investigation.api.SearchResult;
import com.dlp.platform.investigation.api.StoreEvidenceRequest;
import com.dlp.platform.investigation.api.StoreEvidenceResponse;
import com.dlp.platform.investigation.config.InvestigationProperties;
import com.dlp.platform.investigation.repository.EvidenceStore;
import com.dlp.platform.investigation.repository.InMemoryEvidenceStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 调查服务单元测试（Req 9.1–9.7 / 15.1–15.5 的边界与错误分支）。
 */
class InvestigationServiceTest {

    private static final String TENANT = "t1";

    private InMemoryEventStore eventStore;
    private InMemoryObjectStore objectStore;
    private InMemoryEvidenceStore evidenceStore;
    private InMemoryGraphStore graphStore;
    private InvestigationService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        eventStore = new InMemoryEventStore();
        objectStore = new InMemoryObjectStore();
        evidenceStore = new InMemoryEvidenceStore();
        graphStore = new InMemoryGraphStore();
        service = new InvestigationService(eventStore, objectStore, evidenceStore,
                new TenantGuard(new InMemorySecurityAuditAlerter()),
                new InvestigationProperties(1024, 90, 1000, 500, 180),
                new IocValidator(), new InMemorySecurityAuditAlerter(), graphStore);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private void persistEvent(String eventId, String text) {
        eventStore.persist(new TelemetryEvent(eventId, TENANT, Channel.FILE, Instant.now(),
                new TelemetryEvent.EventSource("a1", "h1", "u1", "10.0.0.1"),
                Map.of("filePath", text), Map.of()));
    }

    @Test
    void unifiedSearch_queryTooLong_rejected() {
        assertThatThrownBy(() -> service.unifiedSearch(new SearchRequest("x".repeat(1025), null, null)))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.PARAMETER_OUT_OF_RANGE);
    }

    @Test
    void unifiedSearch_blankQuery_rejected() {
        assertThatThrownBy(() -> service.unifiedSearch(new SearchRequest("  ", null, null)))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.MISSING_PARAMETER);
    }

    @Test
    void unifiedSearch_timeRangeReversed_rejected() {
        Instant now = Instant.now();
        assertThatThrownBy(() -> service.unifiedSearch(new SearchRequest("q", now, now.minusSeconds(60))))
                .isInstanceOf(ValidationException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.INVALID_TIME_RANGE);
    }

    @Test
    void unifiedSearch_spanExceeded_rejected() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-05-01T00:00:00Z"); // >90 天
        assertThatThrownBy(() -> service.unifiedSearch(new SearchRequest("q", from, to)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void unifiedSearch_emptyResult_totalZero() {
        SearchResult result = service.unifiedSearch(new SearchRequest("nothing", null, null));
        assertThat(result.records()).isEmpty();
        assertThat(result.total()).isZero();
    }

    @Test
    void unifiedSearch_happy() {
        persistEvent("e1", "/secret.doc");
        persistEvent("e2", "/public.txt");
        SearchResult result = service.unifiedSearch(new SearchRequest("secret", null, null));
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.records()).hasSize(1);
    }

    @Test
    void huntByIOC_invalidFormat_rejected() {
        assertThatThrownBy(() -> service.huntByIOC(new HuntRequest("ip", "not-an-ip")))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void huntByIOC_unknownType_rejected() {
        assertThatThrownBy(() -> service.huntByIOC(new HuntRequest("foo", "1.2.3.4")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void huntByIOC_happy() {
        persistEvent("e1", "10.0.0.5");
        HuntResult result = service.huntByIOC(new HuntRequest("ip", "10.0.0.5"));
        assertThat(result.matchedEvents()).isEqualTo(1);
    }

    @Test
    void huntByIOC_correlatesGraphNeighbors() {
        // 图中：10.0.0.5 ↔ user-a（访问）、10.0.0.5 ↔ evil.com（通信）、irrelevant（其他租户）
        graphStore.addRelationship(new Relationship("10.0.0.5", "user-a", TENANT, RelType.ACCESS, 1.0, Instant.now()));
        graphStore.addRelationship(new Relationship("evil.com", "10.0.0.5", TENANT, RelType.COMMUNICATE, 1.0, Instant.now()));
        graphStore.addRelationship(new Relationship("10.0.0.5", "irrelevant", "other", RelType.ACCESS, 1.0, Instant.now()));

        HuntResult result = service.huntByIOC(new HuntRequest("ip", "10.0.0.5"));

        // 图关联：相邻实体（双向 from/to），跨租户隔离
        assertThat(result.relatedEntities()).containsExactlyInAnyOrder("user-a", "evil.com");
        assertThat(result.graphEdges()).hasSize(2);
        assertThat(result.graphEdges()).allSatisfy(e -> assertThat(e.tenantId()).isEqualTo(TENANT));
    }

    @Test
    void huntByIOC_emptyGraph_returnsEmptyCorrelation() {
        HuntResult result = service.huntByIOC(new HuntRequest("ip", "10.0.0.5"));
        assertThat(result.relatedEntities()).isEmpty();
        assertThat(result.graphEdges()).isEmpty();
        // 仍返回事件检索结果
        assertThat(result.matchedEvents()).isZero();
    }

    @Test
    void expandIoc_multiHopBfsCollectsSubgraph() {
        // 图：10.0.0.5 → user-a → host-x → deeper；evil.com → 10.0.0.5（双向）
        graphStore.addRelationship(new Relationship("10.0.0.5", "user-a", TENANT, RelType.ACCESS, 1.0, Instant.now()));
        graphStore.addRelationship(new Relationship("user-a", "host-x", TENANT, RelType.ACCESS, 1.0, Instant.now()));
        graphStore.addRelationship(new Relationship("host-x", "deeper", TENANT, RelType.ACCESS, 1.0, Instant.now()));
        graphStore.addRelationship(new Relationship("evil.com", "10.0.0.5", TENANT, RelType.COMMUNICATE, 1.0, Instant.now()));

        IocExpansion exp = service.expandIoc(new IocExpandRequest("ip", "10.0.0.5", 2));

        // depth=2: 10.0.0.5(根) → user-a(hop1) → host-x(hop2)；evil.com(hop1)；"deeper" 在 hop3 超 depth
        assertThat(exp.root()).isEqualTo("10.0.0.5");
        assertThat(exp.nodes()).contains("10.0.0.5", "user-a", "evil.com", "host-x");
        assertThat(exp.nodes()).doesNotContain("deeper"); // 超 depth
        assertThat(exp.edges()).hasSize(3); // 遍历到的边：根→user-a、evil.com→根、user-a→host-x（host-x→deeper 未遍历）
        assertThat(exp.truncated()).isTrue(); // host-x 还有 deeper 邻居 → 截断
    }

    @Test
    void expandIoc_depth1_singleHop() {
        graphStore.addRelationship(new Relationship("10.0.0.5", "user-a", TENANT, RelType.ACCESS, 1.0, Instant.now()));
        graphStore.addRelationship(new Relationship("user-a", "host-x", TENANT, RelType.ACCESS, 1.0, Instant.now()));
        IocExpansion exp = service.expandIoc(new IocExpandRequest("ip", "10.0.0.5", 1));
        assertThat(exp.nodes()).containsExactlyInAnyOrder("10.0.0.5", "user-a");
        assertThat(exp.edges()).hasSize(1);
        assertThat(exp.truncated()).isTrue(); // user-a 还有 host-x
    }

    @Test
    void expandIoc_emptyGraph_returnsRootOnly() {
        IocExpansion exp = service.expandIoc(new IocExpandRequest("ip", "10.0.0.5", 3));
        assertThat(exp.nodes()).containsExactly("10.0.0.5");
        assertThat(exp.edges()).isEmpty();
        assertThat(exp.truncated()).isFalse();
    }

    @Test
    void collectEvidence_caseNotFound_rejected() {
        assertThatThrownBy(() -> service.collectEvidence(new CollectEvidenceRequest("case1", List.of("ref1"))))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void collectEvidence_unresolvableRef_rejected() {
        StoreEvidenceResponse ev = service.storeEvidence(new StoreEvidenceRequest("case1", "content"));
        // 引用一个不存在的证据
        assertThatThrownBy(() -> service.collectEvidence(new CollectEvidenceRequest("case1",
                List.of(ev.evidenceId(), "missing"))))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.NOT_FOUND);
    }

    @Test
    void collectEvidence_happy() {
        StoreEvidenceResponse ev1 = service.storeEvidence(new StoreEvidenceRequest("case1", "c1"));
        StoreEvidenceResponse ev2 = service.storeEvidence(new StoreEvidenceRequest("case1", "c2"));
        EvidenceBundle bundle = service.collectEvidence(new CollectEvidenceRequest("case1",
                List.of(ev1.evidenceId(), ev2.evidenceId())));
        assertThat(bundle.evidence()).hasSize(2);
    }

    @Test
    void storeEvidence_happy_registersHashAndLocks() {
        StoreEvidenceResponse resp = service.storeEvidence(new StoreEvidenceRequest("case1", "content"));
        assertThat(resp.hash()).isNotBlank();
        assertThat(objectStore.exists(resp.objectRef())).isTrue();
        assertThat(evidenceStore.exists(TENANT, resp.evidenceId())).isTrue();
    }

    @Test
    void storeEvidence_hashRegistrationFails_rejectsAndKeepsRawObject() {
        evidenceStore.setRegisterFailing(true);
        assertThatThrownBy(() -> service.storeEvidence(new StoreEvidenceRequest("case1", "content")))
                .isInstanceOf(BusinessRuleException.class);
        evidenceStore.setRegisterFailing(false);
        // 证据未登记（不可用）；原始数据保留在对象存储
        assertThat(evidenceStore.findByCase(TENANT, "case1")).isEmpty();
    }

    @Test
    void verifyIntegrity_intactAfterStore() {
        StoreEvidenceResponse ev = service.storeEvidence(new StoreEvidenceRequest("case1", "content"));
        IntegrityResponse resp = service.verifyIntegrity(ev.evidenceId());
        assertThat(resp.intact()).isTrue();
    }

    @Test
    void verifyIntegrity_detectsTamper() {
        StoreEvidenceResponse ev = service.storeEvidence(new StoreEvidenceRequest("case1", "content"));
        // 篡改对象内容（同 ref 重写）
        objectStore.put(TENANT, "ev-" + ev.evidenceId(), "tampered".getBytes());
        IntegrityResponse resp = service.verifyIntegrity(ev.evidenceId());
        assertThat(resp.intact()).isFalse();
        assertThat(evidenceStore.isCompromised(TENANT, ev.evidenceId())).isTrue();
    }

    @Test
    void deleteEvidence_wormLocked_rejected() {
        StoreEvidenceResponse ev = service.storeEvidence(new StoreEvidenceRequest("case1", "content"));
        assertThatThrownBy(() -> service.deleteEvidence(ev.evidenceId()))
                .isInstanceOf(BusinessRuleException.class)
                .matches(e -> ((PlatformException) e).getErrorCode() == ErrorCode.STATE_TRANSITION_ILLEGAL);
    }
}
