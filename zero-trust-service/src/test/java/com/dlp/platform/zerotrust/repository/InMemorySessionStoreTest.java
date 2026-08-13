package com.dlp.platform.zerotrust.repository;

import com.dlp.platform.zerotrust.domain.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link InMemorySessionStore} 单测：put/findById/租户隔离/expire/clear。
 */
class InMemorySessionStoreTest {

    private InMemorySessionStore store;

    @BeforeEach
    void setup() {
        store = new InMemorySessionStore();
    }

    private Session activeSession(String id, String tenant) {
        return new Session(id, tenant, "subject-" + id, Instant.now().plusSeconds(3600), true);
    }

    private Session expiredSession(String id, String tenant) {
        return new Session(id, tenant, "subject-" + id, Instant.now().minusSeconds(60), true);
    }

    @Test
    void findById_empty_returnsEmpty() {
        assertThat(store.findById("t1", "s1")).isEmpty();
    }

    @Test
    void put_thenFindById_returnsSession() {
        Session s = activeSession("s1", "t1");
        store.put(s);

        Optional<Session> result = store.findById("t1", "s1");
        assertThat(result).isPresent();
        assertThat(result.get()).isEqualTo(s);
    }

    @Test
    void put_overwriteById_replacesSession() {
        Session s1 = new Session("s1", "t1", "alice", Instant.now().plusSeconds(3600), true);
        Session s2 = new Session("s1", "t1", "bob", Instant.now().plusSeconds(7200), true);
        store.put(s1);
        store.put(s2);

        Optional<Session> result = store.findById("t1", "s1");
        assertThat(result).isPresent();
        assertThat(result.get()).isEqualTo(s2);
        assertThat(result.get().subject()).isEqualTo("bob");
    }

    @Test
    void findById_tenantIsolation_wrongTenantReturnsEmpty() {
        Session s = activeSession("s1", "t1");
        store.put(s);

        // same sessionId, different tenant -> must not leak
        assertThat(store.findById("t2", "s1")).isEmpty();
        assertThat(store.findById("t1", "s1")).isPresent();
    }

    @Test
    void findById_unknownSessionId_returnsEmpty() {
        store.put(activeSession("s1", "t1"));

        assertThat(store.findById("t1", "nonexistent")).isEmpty();
    }

    @Test
    void put_expiredSession_stillRetrievable() {
        // store does not purge expired; findById returns regardless of expiry
        Session expired = expiredSession("s1", "t1");
        store.put(expired);

        Optional<Session> result = store.findById("t1", "s1");
        assertThat(result).isPresent();
        assertThat(result.get()).isEqualTo(expired);
    }

    @Test
    void put_inactiveSession_stillRetrievable() {
        Session inactive = new Session("s1", "t1", "alice", Instant.now().plusSeconds(3600), false);
        store.put(inactive);

        Optional<Session> result = store.findById("t1", "s1");
        assertThat(result).isPresent();
        assertThat(result.get().active()).isFalse();
    }

    @Test
    void clear_removesAllSessions() {
        store.put(activeSession("s1", "t1"));
        store.put(activeSession("s2", "t2"));

        store.clear();

        assertThat(store.findById("t1", "s1")).isEmpty();
        assertThat(store.findById("t2", "s2")).isEmpty();
    }

    @Test
    void clear_onEmptyStore_isNoop() {
        store.clear();
        assertThat(store.findById("t1", "s1")).isEmpty();
    }

    @Test
    void put_multipleSessions_allRetrievableByTenant() {
        store.put(activeSession("s1", "t1"));
        store.put(activeSession("s2", "t1"));
        store.put(activeSession("s3", "t2"));

        assertThat(store.findById("t1", "s1")).isPresent();
        assertThat(store.findById("t1", "s2")).isPresent();
        assertThat(store.findById("t2", "s3")).isPresent();
        assertThat(store.findById("t1", "s3")).isEmpty();
    }
}
