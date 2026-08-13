package com.dlp.platform.ueba.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.model.Entity;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.storage.InMemoryGraphStore;
import com.dlp.platform.common.storage.LineageGraph;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ueba.api.EntityProfile;
import com.dlp.platform.ueba.api.EntityRiskScore;
import com.dlp.platform.ueba.api.GraphRequest;
import com.dlp.platform.ueba.api.PeerGroup;
import com.dlp.platform.ueba.config.UebaProperties;
import com.dlp.platform.ueba.repository.EntityStore;
import com.dlp.platform.ueba.repository.InMemoryEntityStore;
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
 * UEBA 服务单元测试（Req 6.1–6.7 的边界与错误分支）。
 */
class UebaServiceTest {

    private static final String TENANT = "t1";

    private EntityStore entityStore;
    private InMemoryGraphStore graphStore;
    private TenantGuard guard;
    private UebaService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        entityStore = new InMemoryEntityStore();
        graphStore = new InMemoryGraphStore();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new UebaService(entityStore, graphStore, guard, new UebaProperties(5, 6));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private void putEntity(String id, double score) {
        entityStore.put(new EntityStore.StoredEntity(id, TENANT, EntityType.USER,
                Map.of("dept", "eng"), score, new Entity.BehaviorBaseline(10, 2, 1000),
                List.of("peer1", "peer2")));
    }

    private void chain(String... ids) {
        for (int i = 0; i < ids.length - 1; i++) {
            graphStore.addRelationship(new Relationship(ids[i], ids[i + 1], TENANT, RelType.ACCESS, 1.0, Instant.now()));
        }
    }

    @Test
    void entityNotFound_profile_rejected() {
        assertThatThrownBy(() -> service.getEntityProfile("missing")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void entityNotFound_graph_rejected() {
        assertThatThrownBy(() -> service.getRelationshipGraph("missing", new GraphRequest(3)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getEntityProfile_happy() {
        putEntity("u1", 42);
        EntityProfile profile = service.getEntityProfile("u1");
        assertThat(profile.type()).isEqualTo(EntityType.USER);
        assertThat(profile.peerGroup()).containsExactly("peer1", "peer2");
    }

    @Test
    void getPeerGroup_happy() {
        putEntity("u1", 42);
        PeerGroup pg = service.getPeerGroup("u1");
        assertThat(pg.members()).containsExactly("peer1", "peer2");
    }

    @Test
    void scoreEntity_clampedTo0_100() {
        putEntity("u1", 150);
        putEntity("u2", -5);
        assertThat(service.scoreEntity("u1").score()).isEqualTo(100.0);
        assertThat(service.scoreEntity("u2").score()).isEqualTo(0.0);
    }

    @Test
    void graph_depthOutOfRange_rejected() {
        putEntity("u1", 10);
        assertThatThrownBy(() -> service.getRelationshipGraph("u1", new GraphRequest(0)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.getRelationshipGraph("u1", new GraphRequest(7)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void graph_happy_fullSubgraph() {
        putEntity("a", 10);
        chain("a", "b", "c", "d"); // 3 edges
        LineageGraph g = service.getRelationshipGraph("a", new GraphRequest(6));
        assertThat(g.nodes()).containsExactlyInAnyOrder("a", "b", "c", "d");
        assertThat(g.edges()).hasSize(3);
        assertThat(g.depth()).isEqualTo(3);
        assertThat(g.truncated()).isFalse();
    }

    @Test
    void graph_timeout_returnsPartialSubgraphTruncated() {
        // timeout=0：完成第 1 层后熔断
        service = new UebaService(entityStore, graphStore, guard, new UebaProperties(0, 6));
        putEntity("a", 10);
        chain("a", "b", "c", "d");
        LineageGraph g = service.getRelationshipGraph("a", new GraphRequest(6));
        assertThat(g.depth()).isEqualTo(1);          // 仅完成 1 跳
        assertThat(g.truncated()).isTrue();          // 标示受限深度部分子图
        assertThat(g.nodes()).containsExactlyInAnyOrder("a", "b");
        assertThat(g.edges()).hasSize(1);
    }
}
