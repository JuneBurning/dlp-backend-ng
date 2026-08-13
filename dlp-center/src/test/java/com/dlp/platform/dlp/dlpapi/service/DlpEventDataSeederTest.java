package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.storage.EventQuery;
import com.dlp.platform.common.storage.InMemoryAlertStore;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.storage.InMemoryVectorStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DLP 事件种子装载器单元测试（seeding + idempotency）。
 * 纯单元：真 in-mem AlertStore/ObjectStore/VectorStore/EventSink（InMemoryEventStore）。
 */
class DlpEventDataSeederTest {

    private static final String TENANT = "t-default";

    private InMemoryAlertStore alertStore;
    private InMemoryObjectStore objectStore;
    private InMemoryVectorStore vectorStore;
    private InMemoryEventStore eventStore;
    private DlpEventDataSeeder seeder;

    @BeforeEach
    void setup() {
        alertStore = new InMemoryAlertStore();
        objectStore = new InMemoryObjectStore();
        vectorStore = new InMemoryVectorStore();
        eventStore = new InMemoryEventStore();
        seeder = new DlpEventDataSeeder(alertStore, objectStore, vectorStore, eventStore);
    }

    @Test
    void run_seeds8Alerts() {
        seeder.run(new DefaultApplicationArguments());

        assertThat(alertStore.count(TENANT)).isEqualTo(8);
        assertThat(alertStore.findById(TENANT, "e-001")).isPresent();
        assertThat(alertStore.findById(TENANT, "e-008")).isPresent();
        assertThat(alertStore.findById(TENANT, "e-009")).isEmpty();
    }

    @Test
    void run_seededAlertsHaveExpectedSeverityAndStatus() {
        seeder.run(new DefaultApplicationArguments());

        var e002 = alertStore.findById(TENANT, "e-002").orElseThrow();
        assertThat(e002.severity()).isEqualTo(AlertSeverity.CRITICAL);
        assertThat(e002.status()).isEqualTo(AlertStatus.INVESTIGATING);
        assertThat(e002.domain()).isEqualTo("im");

        var e008 = alertStore.findById(TENANT, "e-008").orElseThrow();
        assertThat(e008.severity()).isEqualTo(AlertSeverity.LOW);
        assertThat(e008.status()).isEqualTo(AlertStatus.NEW);
    }

    @Test
    void run_seedsEvidenceInObjectStore() {
        seeder.run(new DefaultApplicationArguments());

        // 每事件一条证据快照，objectStore 按 ref 幂等覆盖
        assertThat(objectStore.count()).isEqualTo(8);
        byte[] evidence = objectStore.get(TENANT + "/evidence/e-001");
        assertThat(evidence).isNotNull();
        assertThat(new String(evidence)).contains("e-001").contains("screen_recording");
    }

    @Test
    void run_seedsVectorsInVectorStore() {
        seeder.run(new DefaultApplicationArguments());

        // 8 条向量，search topK=10 应返回 8
        var hits = vectorStore.search(TENANT, new float[]{0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f}, 10);
        assertThat(hits).hasSize(8);
        // 元数据含 eventId 与 severity
        assertThat(hits.get(0).metadata()).containsKey("eventId");
        assertThat(hits.get(0).metadata()).containsKey("severity");
    }

    @Test
    void run_seeds12AuditTelemetryEvents() {
        seeder.run(new DefaultApplicationArguments());

        var page = eventStore.search(TENANT,
                new EventQuery(null, null, null, null), PageRequest.of(1, 100));

        assertThat(page.getData()).hasSize(12);
        assertThat(page.getTotalCount()).isEqualTo(12);
    }

    @Test
    void run_idempotentByKey_runningTwiceKeepsConsistentState() {
        seeder.run(new DefaultApplicationArguments());
        seeder.run(new DefaultApplicationArguments());

        // ObjectStore / VectorStore 按 key/id 覆盖 → 数量不变（幂等）
        assertThat(objectStore.count()).isEqualTo(8);
        assertThat(vectorStore.search(TENANT, new float[8], 10)).hasSize(8);
        // AlertStore 按 alertId（byId map）覆盖 → findById 仍返回单条且一致
        var e001 = alertStore.findById(TENANT, "e-001").orElseThrow();
        assertThat(e001.domain()).isEqualTo("email");
        // EventStore 按 eventId 覆盖 → findById 仍单条
        assertThat(eventStore.findById(TENANT, "a-usb-1")).isPresent();
    }

    @Test
    void run_nullArgs_doesNotThrow() {
        // ApplicationRunner 入参未使用，null 应安全
        seeder.run(null);
        assertThat(alertStore.count(TENANT)).isEqualTo(8);
    }
}
