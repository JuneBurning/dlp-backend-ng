package com.dlp.platform.etl.stage;

import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.AssetStore;
import com.dlp.platform.common.storage.EventSearchStore;
import com.dlp.platform.common.storage.EventQuery;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.storage.GeoStore;
import com.dlp.platform.common.storage.InMemoryAssetStore;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryGeoStore;
import com.dlp.platform.etl.pipeline.EtlContext;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * EnrichStage 深富化测试：seed 资产/地理/最近事件 store，断言 labels 被正确 stamp。
 * 含降级用例（无命中、store 抛错不阻断链）。
 */
class EnrichStageTest {

    private InMemoryAssetStore assetStore() {
        InMemoryAssetStore s = new InMemoryAssetStore();
        s.seed(new AssetStore.AssetInfo("ast-1", "win-srv-01", "alice", "infra", "high", "Linux", "DC1"),
                "t1", "win-srv-01", "10.0.0.1", "admin");
        return s;
    }

    private InMemoryGeoStore geoStore() {
        InMemoryGeoStore g = new InMemoryGeoStore();
        g.seed("t1", "10.0.0.1", new GeoStore.GeoInfo("China", "CN", "Hangzhou", "AS123"));
        return g;
    }

    private EtlContext ctxWithEvent(String host, String ip, String user) {
        TelemetryEvent.EventSource src = new TelemetryEvent.EventSource("agent-1", host, user, ip);
        TelemetryEvent event = new TelemetryEvent("e-1", "t1", Channel.NETWORK, Instant.now(),
                src, Map.of("filePath", "/secret.doc"), Map.of());
        EtlContext ctx = EtlContext.init("{}", "SIEM", "t1", "tr1");
        ctx.setNormalized(event);
        ctx.setChannel(Channel.NETWORK);
        return ctx;
    }

    @Test
    void enrichesAssetAndGeoLabelsWhenMatched() {
        EnrichStage stage = new EnrichStage(assetStore(), geoStore(), new InMemoryEventStore());
        EtlContext ctx = ctxWithEvent("win-srv-01", "10.0.0.1", "admin");

        stage.process(ctx);

        Map<String, String> labels = ctx.getNormalized().labels();
        assertThat(labels).containsEntry("assetId", "ast-1");
        assertThat(labels).containsEntry("assetOwner", "alice");
        assertThat(labels).containsEntry("assetDept", "infra");
        assertThat(labels).containsEntry("assetCriticality", "high");
        assertThat(labels).containsEntry("geoCountry", "China");
        assertThat(labels).containsEntry("geoCountryCode", "CN");
        assertThat(labels).containsEntry("geoCity", "Hangzhou");
        assertThat(labels).containsEntry("geoAsn", "AS123");
        assertThat(labels).containsEntry("recentEventCount", "0"); // 空事件库
        // 字段规整仍生效
        assertThat(labels).containsEntry("sourceType", "SIEM");
        assertThat(labels).containsEntry("domain", "network");
    }

    @Test
    void noMatchStillStampsRecentCountAndDomain() {
        EnrichStage stage = new EnrichStage(new InMemoryAssetStore(), new InMemoryGeoStore(), new InMemoryEventStore());
        EtlContext ctx = ctxWithEvent("unknown-host", "10.0.0.2", "nobody");

        stage.process(ctx);

        Map<String, String> labels = ctx.getNormalized().labels();
        assertThat(labels).doesNotContainKey("assetId");
        assertThat(labels).doesNotContainKey("geoCountry");
        assertThat(labels).containsEntry("recentEventCount", "0");
        assertThat(labels).containsEntry("domain", "network");
    }

    @Test
    void storeFailureDoesNotBreakChain() {
        // 抛错的 store 不应中断链
        AssetStore failingAsset = (tenantId, host, ip, user) -> {
            throw new IllegalStateException("asset down");
        };
        GeoStore failingGeo = (tenantId, ip) -> {
            throw new IllegalStateException("geo down");
        };
        EventSearchStore failingSearch = new EventSearchStore() {
            @Override
            public Page<TelemetryEvent> search(String tenantId, EventQuery query, PageRequest page) {
                throw new IllegalStateException("search down");
            }

            @Override
            public Optional<TelemetryEvent> findById(String tenantId, String eventId) {
                return Optional.empty();
            }
        };
        EnrichStage stage = new EnrichStage(failingAsset, failingGeo, failingSearch);
        EtlContext ctx = ctxWithEvent("win-srv-01", "10.0.0.1", "admin");

        stage.process(ctx);

        Map<String, String> labels = ctx.getNormalized().labels();
        assertThat(labels).doesNotContainKey("assetId");
        assertThat(labels).doesNotContainKey("geoCountry");
        assertThat(labels).doesNotContainKey("recentEventCount");
        assertThat(labels).containsEntry("domain", "network");
    }

    @Test
    void recentEventCountReflectsPriorEvents() {
        InMemoryEventStore store = new InMemoryEventStore();
        // 预置一条同 host 的历史事件
        store.persist(new TelemetryEvent("old-1", "t1", Channel.NETWORK, Instant.now(),
                new TelemetryEvent.EventSource("a", "win-srv-01", "u", "10.0.0.1"),
                Map.of("filePath", "/x"), Map.of()));
        EnrichStage stage = new EnrichStage(assetStore(), geoStore(), store);

        EtlContext ctx = ctxWithEvent("win-srv-01", "10.0.0.1", "admin");
        stage.process(ctx);

        assertThat(ctx.getNormalized().labels()).containsEntry("recentEventCount", "1");
    }

    @Test
    void nullNormalizedDoesNotThrow() {
        EnrichStage stage = new EnrichStage(assetStore(), geoStore(), new InMemoryEventStore());
        EtlContext ctx = EtlContext.init("{}", "SIEM", "t1", "tr1");
        ctx.setNormalized(null); // normalize 阶段未产出
        stage.process(ctx); // 不应抛
        assertThat(ctx.getNormalized()).isNull();
    }
}
