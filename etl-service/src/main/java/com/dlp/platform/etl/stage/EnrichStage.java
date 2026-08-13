package com.dlp.platform.etl.stage;

import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.AssetStore;
import com.dlp.platform.common.storage.EventQuery;
import com.dlp.platform.common.storage.EventSearchStore;
import com.dlp.platform.common.storage.GeoStore;
import com.dlp.platform.etl.pipeline.EtlContext;
import com.dlp.platform.etl.pipeline.PipelineBase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * 富化 stage（v2 深富化）。
 * <p>注入三个平台 store 做真实富化（均带内存兜底，查询失败降级不阻断链）：
 * <ul>
 *   <li>{@link AssetStore}：按 host/ip/user 查资产，stamp assetId/owner/dept/criticality/os/location。</li>
 *   <li>{@link GeoStore}：按 ip 查地理，stamp geoCountry/geoCountryCode/geoCity/geoAsn。</li>
 *   <li>{@link EventSearchStore}：按 host 查近 {@value #RECENT_WINDOW_MINUTES} 分钟同租户事件计数，stamp recentEventCount。</li>
 * </ul>
 * 同时保留 v1 轻量字段规整（host/user 大小写、sourceType/domain label）。
 * <p>TelemetryEvent 为不可变 record，富化后本地 copy 重建（不改 platform-common）。
 */
@Component
public class EnrichStage extends PipelineBase<EtlContext> {

    private static final Logger log = LoggerFactory.getLogger(EnrichStage.class);
    private static final long RECENT_WINDOW_MINUTES = 5;

    private final AssetStore assetStore;
    private final GeoStore geoStore;
    private final EventSearchStore eventSearchStore;

    public EnrichStage(AssetStore assetStore, GeoStore geoStore, EventSearchStore eventSearchStore) {
        super("enrichStage");
        this.assetStore = assetStore;
        this.geoStore = geoStore;
        this.eventSearchStore = eventSearchStore;
    }

    @Override
    public void process(EtlContext ctx) {
        long start = System.currentTimeMillis();
        TelemetryEvent event = ctx.getNormalized();
        if (event != null) {
            TelemetryEvent.EventSource src = event.source() != null
                    ? event.source()
                    : new TelemetryEvent.EventSource(null, null, null, null);
            String host = src.host();
            String ip = src.ip();
            String user = src.user();

            Map<String, String> labels = new HashMap<>(event.labels());
            labels.putIfAbsent("sourceType", ctx.getSourceType() == null ? "UNKNOWN" : ctx.getSourceType());
            labels.putIfAbsent("domain", domainFor(event.channel()));

            enrichAsset(ctx, labels, host, ip, user);
            enrichGeo(ctx, labels, ip);
            enrichRecent(ctx, labels, host);

            TelemetryEvent.EventSource normSrc = new TelemetryEvent.EventSource(
                    trim(src.agentId()), trimLower(src.host()), trimLower(src.user()), trim(src.ip()));
            ctx.setNormalized(new TelemetryEvent(
                    event.eventId(), event.tenantId(), event.channel(), event.timestamp(),
                    normSrc, event.payload(), Map.copyOf(labels)
            ));
        }
        forward(ctx);
        logCostTime(name, start);
    }

    private void enrichAsset(EtlContext ctx, Map<String, String> labels, String host, String ip, String user) {
        try {
            assetStore.lookup(ctx.getTenantId(), host, ip, user).ifPresent(a -> {
                putIf(labels, "assetId", a.assetId());
                putIf(labels, "assetOwner", a.owner());
                putIf(labels, "assetDept", a.department());
                putIf(labels, "assetCriticality", a.criticality());
                putIf(labels, "assetOs", a.os());
                putIf(labels, "assetLocation", a.location());
            });
        } catch (Exception e) {
            log.debug("资产富化失败 trace={}: {}", ctx.getTraceId(), e.getMessage());
        }
    }

    private void enrichGeo(EtlContext ctx, Map<String, String> labels, String ip) {
        try {
            geoStore.lookup(ctx.getTenantId(), ip).ifPresent(g -> {
                putIf(labels, "geoCountry", g.country());
                putIf(labels, "geoCountryCode", g.countryCode());
                putIf(labels, "geoCity", g.city());
                putIf(labels, "geoAsn", g.asn());
            });
        } catch (Exception e) {
            log.debug("地理富化失败 trace={}: {}", ctx.getTraceId(), e.getMessage());
        }
    }

    private void enrichRecent(EtlContext ctx, Map<String, String> labels, String host) {
        if (host == null || host.isBlank()) {
            return;
        }
        try {
            Instant to = Instant.now();
            Instant from = to.minusSeconds(RECENT_WINDOW_MINUTES * 60);
            long count = eventSearchStore.search(ctx.getTenantId(),
                    new EventQuery(null, from, to, host),
                    PageRequest.of(1, 1)).getTotalCount();
            labels.put("recentEventCount", String.valueOf(count));
        } catch (Exception e) {
            log.debug("最近事件关联失败 trace={}: {}", ctx.getTraceId(), e.getMessage());
        }
    }

    private static String domainFor(Channel channel) {
        if (channel == Channel.NETWORK) {
            return "network";
        }
        if (channel == Channel.CLOUD) {
            return "cloud";
        }
        return "endpoint";
    }

    private static void putIf(Map<String, String> labels, String k, String v) {
        if (v != null && !v.isBlank()) {
            labels.putIfAbsent(k, v);
        }
    }

    private static String trim(String s) {
        return s == null ? null : s.trim().isEmpty() ? null : s.trim();
    }

    private static String trimLower(String s) {
        String t = trim(s);
        return t == null ? null : t.toLowerCase();
    }
}
