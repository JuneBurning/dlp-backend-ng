package com.dlp.flink.util;

import com.dlp.flink.config.JobConfig;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.model.Alert;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.apache.flink.configuration.Configuration;
import org.apache.flink.streaming.api.functions.async.ResultFuture;
import org.apache.flink.streaming.api.functions.async.RichAsyncFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 异步 IOC 查询（移植自 secbrain {@code AsyncQueryIocIp}）。
 *
 * <p>对网络连接事件的源/目的 IP 做 IOC 命中判定：
 * <ol>
 *   <li>布隆预筛（{@link BloomFilterHelper}，资源缺失则跳过）；</li>
 *   <li>Caffeine 缓存命中直接返回；</li>
 *   <li>否则查 IOC 集（classpath {@code ioc-ips.txt}，一行一 IP）。</li>
 * </ol>
 * 命中 → 产 {@link Alert}（ruleId={@code netsec.malicious_ip}）。{@code ioc.source=http} 时为真实 threat-intel 留扩展点。
 */
public class AsyncIocQuery extends RichAsyncFunction<com.dlp.flink.netsec.NetworkEvent, Alert> {

    private static final Logger log = LoggerFactory.getLogger(AsyncIocQuery.class);
    public static final String RULE_ID = "netsec.malicious_ip";

    private final String bloomResource;
    private final int cacheMaxSize;
    private final String iocSource;

    private transient BloomFilterHelper bloom;
    private transient Cache<String, Boolean> cache;
    private transient Set<String> iocSet;

    public AsyncIocQuery(JobConfig cfg) {
        this.bloomResource = cfg.bloomFilterResource();
        this.cacheMaxSize = cfg.iocCacheMaxSize();
        this.iocSource = cfg.iocSource();
    }

    @Override
    public void open(Configuration parameters) {
        bloom = BloomFilterHelper.getInstance(bloomResource);
        cache = Caffeine.newBuilder().maximumSize(cacheMaxSize).expireAfterAccess(10, TimeUnit.MINUTES).build();
        iocSet = loadIocSet();
        log.info("AsyncIocQuery 初始化：bloom={} IOC 数={} source={}", bloom.isPresent(), iocSet.size(), iocSource);
    }

    @Override
    public void asyncInvoke(com.dlp.flink.netsec.NetworkEvent event, ResultFuture<Alert> resultFuture) {
        String ip = pickIp(event);
        if (ip == null) {
            resultFuture.complete(Collections.emptyList());
            return;
        }
        Boolean cached = cache.getIfPresent(ip);
        if (cached != null) {
            resultFuture.complete(cached ? Collections.singletonList(toAlert(event)) : Collections.emptyList());
            return;
        }
        // 布隆预筛：若资源存在且不命中，跳过全量查询
        if (bloom.isPresent() && !bloom.mightContain(ip)) {
            cache.put(ip, false);
            resultFuture.complete(Collections.emptyList());
            return;
        }
        boolean hit = iocSet.contains(ip);
        cache.put(ip, hit);
        resultFuture.complete(hit ? Collections.singletonList(toAlert(event)) : Collections.emptyList());
    }

    @Override
    public void timeout(com.dlp.flink.netsec.NetworkEvent input, ResultFuture<Alert> resultFuture) {
        log.warn("AsyncIocQuery 超时 ip={}", pickIp(input));
        resultFuture.complete(Collections.emptyList());
    }

    private static String pickIp(com.dlp.flink.netsec.NetworkEvent e) {
        return (e.srcIp != null && !e.srcIp.isBlank()) ? e.srcIp : e.dstIp;
    }

    private static Alert toAlert(com.dlp.flink.netsec.NetworkEvent e) {
        return com.dlp.flink.netsec.Alerts.of(
                e.tenantId, RULE_ID, "network", AlertSeverity.HIGH, 75,
                e.eventId, e.assetId + ":" + pickIp(e),
                e.timestamp / 60_000L);
    }

    private static Set<String> loadIocSet() {
        Set<String> set = new HashSet<>();
        try (InputStream in = AsyncIocQuery.class.getClassLoader().getResourceAsStream("ioc-ips.txt");
             BufferedReader r = in == null ? null : new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            if (r != null) {
                String line;
                while ((line = r.readLine()) != null) {
                    line = line.trim();
                    if (!line.isEmpty() && !line.startsWith("#")) {
                        set.add(line);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("加载 ioc-ips.txt 失败: {}", e.getMessage());
        }
        return set;
    }
}
