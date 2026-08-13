package com.dlp.platform.audit.repository;

import com.dlp.platform.audit.repository.ExportJobStore.ExportJob;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InMemoryExportJobStore} 单测：create/get/clear。
 */
class InMemoryExportJobStoreTest {

    private InMemoryExportJobStore store;

    @BeforeEach
    void setup() {
        store = new InMemoryExportJobStore();
    }

    @Test
    void get_unknownJobId_returnsEmpty() {
        assertThat(store.get("nonexistent")).isEmpty();
    }

    @Test
    void create_thenGet_returnsPendingJob() {
        Instant before = Instant.now();
        String jobId = store.create("t1", "dlp-events");

        assertThat(jobId).isNotBlank();

        Optional<ExportJob> result = store.get(jobId);
        assertThat(result).isPresent();
        ExportJob job = result.get();
        assertThat(job.jobId()).isEqualTo(jobId);
        assertThat(job.tenantId()).isEqualTo("t1");
        assertThat(job.channel()).isEqualTo("dlp-events");
        assertThat(job.status()).isEqualTo("pending");
        assertThat(job.createdAt()).isNotNull();
        assertThat(job.createdAt()).isAfterOrEqualTo(before);
    }

    @Test
    void create_generatesUniqueJobIds() {
        String id1 = store.create("t1", "c1");
        String id2 = store.create("t1", "c1");

        assertThat(id1).isNotEqualTo(id2);
    }

    @Test
    void create_differentTenantsAndChannels_preserved() {
        String id1 = store.create("t1", "c1");
        String id2 = store.create("t2", "c2");

        assertThat(store.get(id1).orElseThrow().tenantId()).isEqualTo("t1");
        assertThat(store.get(id1).orElseThrow().channel()).isEqualTo("c1");
        assertThat(store.get(id2).orElseThrow().tenantId()).isEqualTo("t2");
        assertThat(store.get(id2).orElseThrow().channel()).isEqualTo("c2");
    }

    @Test
    void get_afterClear_returnsEmpty() {
        String jobId = store.create("t1", "c1");
        assertThat(store.get(jobId)).isPresent();

        store.clear();

        assertThat(store.get(jobId)).isEmpty();
    }

    @Test
    void clear_onEmptyStore_isNoop() {
        store.clear();
        assertThat(store.get("any")).isEmpty();
    }

    @Test
    void create_multipleJobs_allRetrievable() {
        String id1 = store.create("t1", "c1");
        String id2 = store.create("t1", "c2");
        String id3 = store.create("t2", "c1");

        assertThat(store.get(id1)).isPresent();
        assertThat(store.get(id2)).isPresent();
        assertThat(store.get(id3)).isPresent();
    }
}
