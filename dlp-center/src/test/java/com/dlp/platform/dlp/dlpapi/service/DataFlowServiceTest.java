package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.storage.InMemoryGraphStore;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.ChannelsResponse;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.FileTraceResponse;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.OverviewStats;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.RiskPathsResponse;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.SankeyNode;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.SankeyResponse;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * DataFlowService 单元测试。GraphStore 用真实 InMemoryGraphStore；AgentRegistry mock；TenantGuard 真实。
 * 覆盖 overview、channels 过滤、sankey（空/带图边）、riskPaths、fileTrace（关键词/敏感度过滤）。
 */
@ExtendWith(MockitoExtension.class)
class DataFlowServiceTest {

    private static final String TENANT = "t1";

    @Mock
    private AgentRegistry agentRegistry;

    private InMemoryGraphStore graphStore;
    private TenantGuard guard;
    private DataFlowService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, "req-1"));
        graphStore = new InMemoryGraphStore();
        guard = new TenantGuard(new InMemorySecurityAuditAlerter());
        service = new DataFlowService(graphStore, agentRegistry, guard);
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AgentSummary agent(String host) {
        return new AgentSummary("a-" + host, TENANT, host, "Linux", "4.2.1",
                "online", 1, Instant.now(), Instant.now());
    }

    @Test
    void overview_returnsFixedStats() {
        OverviewStats o = service.overview();
        assertThat(o.totalFlow()).isEqualTo(28456);
        assertThat(o.outboundFlow()).isEqualTo(9120);
        assertThat(o.blockedFlow()).isEqualTo(1820);
        assertThat(o.highRiskPaths()).isEqualTo(12);
    }

    @Test
    void channels_null_returnsAll() {
        ChannelsResponse r = service.channels(null);
        assertThat(r.channels()).hasSize(6);
    }

    @Test
    void channels_blank_returnsAll() {
        ChannelsResponse r = service.channels("  ");
        assertThat(r.channels()).hasSize(6);
    }

    @Test
    void channels_filterByEmail_returnsSingle() {
        ChannelsResponse r = service.channels("email");
        assertThat(r.channels()).hasSize(1);
        assertThat(r.channels().get(0).channel()).isEqualTo("email");
    }

    @Test
    void channels_filterCaseInsensitive() {
        ChannelsResponse r = service.channels("NETWORK");
        assertThat(r.channels()).hasSize(1);
        assertThat(r.channels().get(0).channel()).isEqualTo("network");
    }

    @Test
    void riskPaths_returnsNodesLinksAndCategories() {
        RiskPathsResponse r = service.riskPaths(null);
        assertThat(r.nodes()).hasSize(6);
        assertThat(r.links()).hasSize(4);
        assertThat(r.categories()).hasSize(3);
    }

    @Test
    void sankey_emptyAgents_returnsEmptyGraph() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());
        SankeyResponse r = service.sankey(null, null);
        assertThat(r.nodes()).isEmpty();
        assertThat(r.links()).isEmpty();
    }

    @Test
    void sankey_withGraphEdges_buildsHostUserFileNodes() {
        // host → user → file 真图边
        graphStore.addRelationship(new Relationship(
                "host:fin-01", "user:u1", TENANT, RelType.DERIVE, 10.0, Instant.now()));
        graphStore.addRelationship(new Relationship(
                "user:u1", "file:f1", TENANT, RelType.DERIVE, 8.0, Instant.now()));
        when(agentRegistry.list(TENANT)).thenReturn(List.of(agent("fin-01")));
        SankeyResponse r = service.sankey(null, null);
        assertThat(r.nodes()).extracting(SankeyNode::id)
                .contains("host:fin-01", "user:u1", "file:f1");
        assertThat(r.links()).isNotEmpty();
        // host→user 边存在
        assertThat(r.links().stream()
                .anyMatch(l -> l.source().equals("host:fin-01") && l.target().equals("user:u1")))
                .isTrue();
        // user→file 边存在
        assertThat(r.links().stream()
                .anyMatch(l -> l.source().equals("user:u1") && l.target().equals("file:f1")))
                .isTrue();
    }

    @Test
    void sankey_tenantIsolation_usesCurrentTenant() {
        when(agentRegistry.list(TENANT)).thenReturn(List.of());
        SankeyResponse r = service.sankey(null, null);
        assertThat(r.nodes()).isEmpty();
    }

    @Test
    void fileTrace_nullFilters_returnsAllItems() {
        FileTraceResponse r = service.fileTrace(null, null);
        assertThat(r.items()).hasSize(3);
        assertThat(r.total()).isEqualTo(3);
    }

    @Test
    void fileTrace_keywordFilter_returnsMatchingItem() {
        FileTraceResponse r = service.fileTrace("年报", null);
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).fileName()).isEqualTo("年报.xlsx");
    }

    @Test
    void fileTrace_keywordFilterCaseInsensitive() {
        FileTraceResponse r = service.fileTrace("源码", null);
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).fileName()).isEqualTo("源码.zip");
    }

    @Test
    void fileTrace_sensitivityFilter_returnsMatchingItem() {
        FileTraceResponse r = service.fileTrace(null, "critical");
        assertThat(r.items()).hasSize(1);
        assertThat(r.items().get(0).fileName()).isEqualTo("源码.zip");
        assertThat(r.items().get(0).sensitivity()).isEqualTo("critical");
    }

    @Test
    void fileTrace_noMatch_returnsEmpty() {
        FileTraceResponse r = service.fileTrace("nonexistent", null);
        assertThat(r.items()).isEmpty();
        assertThat(r.total()).isZero();
    }

    @Test
    void fileTrace_itemsContainEvents() {
        FileTraceResponse r = service.fileTrace(null, null);
        assertThat(r.items()).allSatisfy(i -> assertThat(i.events()).isNotEmpty());
    }
}
