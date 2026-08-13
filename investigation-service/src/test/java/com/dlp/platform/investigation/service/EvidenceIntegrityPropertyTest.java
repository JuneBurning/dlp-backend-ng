package com.dlp.platform.investigation.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryGraphStore;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.investigation.api.IntegrityResponse;
import com.dlp.platform.investigation.api.StoreEvidenceRequest;
import com.dlp.platform.investigation.api.StoreEvidenceResponse;
import com.dlp.platform.investigation.config.InvestigationProperties;
import com.dlp.platform.investigation.repository.EvidenceStore;
import com.dlp.platform.investigation.repository.InMemoryEvidenceStore;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.From;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property 5：证据完整性（Req 15.1/15.2）。
 * 存入后内容未变 → 完整；篡改内容 → 不完整并被标记受损。
 */
class EvidenceIntegrityPropertyTest {

    @Property(tries = 50)
    void evidenceIntegrityHoldsUntilTampered(@ForAll @From("content") String content) {
        TenantContextHolder.set(new TenantContext("t1", UUID.randomUUID().toString()));
        InMemoryEventStore eventStore = new InMemoryEventStore();
        InMemoryObjectStore objectStore = new InMemoryObjectStore();
        EvidenceStore evidenceStore = new InMemoryEvidenceStore();
        var alerter = new InMemorySecurityAuditAlerter();
        InvestigationService service = new InvestigationService(eventStore, objectStore, evidenceStore,
                new TenantGuard(alerter), new InvestigationProperties(1024, 90, 1000, 500, 180),
                new IocValidator(), alerter, new InMemoryGraphStore());

        // 1. 存入证据 → 立即校验：完整（Property 5：登记哈希 == 存储哈希）
        StoreEvidenceResponse ev = service.storeEvidence(new StoreEvidenceRequest("case1", content));
        IntegrityResponse intact = service.verifyIntegrity(ev.evidenceId());
        assertThat(intact.intact()).isTrue();
        assertThat(intact.registeredHash()).isEqualTo(intact.recomputedHash());

        // 2. 篡改对象内容 → 校验：不完整 + 标记受损
        objectStore.put("t1", "ev-" + ev.evidenceId(), "TAMPERED".getBytes(StandardCharsets.UTF_8));
        IntegrityResponse compromised = service.verifyIntegrity(ev.evidenceId());
        assertThat(compromised.intact()).isFalse();
        assertThat(evidenceStore.isCompromised("t1", ev.evidenceId())).isTrue();
        // 原始登记哈希不被修改
        assertThat(compromised.registeredHash()).isEqualTo(ev.hash());

        TenantContextHolder.clear();
    }

    @Provide
    Arbitrary<String> content() {
        return Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(50);
    }
}
