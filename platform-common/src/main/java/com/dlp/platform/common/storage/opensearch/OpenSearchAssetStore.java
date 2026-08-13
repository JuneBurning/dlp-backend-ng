package com.dlp.platform.common.storage.opensearch;

import com.dlp.platform.common.storage.AssetStore;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.FieldValue;
import org.opensearch.client.opensearch._types.query_dsl.BoolQuery;
import org.opensearch.client.opensearch._types.query_dsl.Query;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.opensearch.client.opensearch.core.search.Hit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * OpenSearch 版资产富化存储。在 {@code dlp.asset.provider=opensearch} 且
 * {@code dlp.search.provider=opensearch}（{@link OpenSearchConfiguration} 提供 client）时启用，
 * 覆盖默认 {@link com.dlp.platform.common.storage.InMemoryAssetStore}。
 * <p>按 host/ip/user 任一 {@code should} 子句在 {@code dlp-assets} 索引匹配，取首条命中。
 * 查询失败降级返回 empty（不阻断 ETL 链）。
 */
public class OpenSearchAssetStore implements AssetStore {

    private static final Logger log = LoggerFactory.getLogger(OpenSearchAssetStore.class);

    private final OpenSearchClient client;
    private final String index;

    public OpenSearchAssetStore(OpenSearchClient client, String index) {
        this.client = client;
        this.index = index;
    }

    @Override
    public Optional<AssetInfo> lookup(String tenantId, String host, String ip, String user) {
        BoolQuery.Builder bool = new BoolQuery.Builder()
                .filter(f -> f.term(t -> t.field("tenant_id").value(FieldValue.of(tenantId))));
        if (host != null && !host.isBlank()) {
            bool.should(s -> s.term(t -> t.field("hostname.keyword").value(FieldValue.of(host))));
        }
        if (ip != null && !ip.isBlank()) {
            bool.should(s -> s.term(t -> t.field("ip").value(FieldValue.of(ip))));
        }
        if (user != null && !user.isBlank()) {
            bool.should(s -> s.term(t -> t.field("user.keyword").value(FieldValue.of(user))));
        }
        try {
            SearchRequest req = new SearchRequest.Builder()
                    .index(index)
                    .query(q -> q.bool(bool.build()))
                    .size(1)
                    .build();
            SearchResponse<Map> resp = client.search(req, Map.class);
            List<Hit<Map>> hits = resp.hits().hits();
            if (hits.isEmpty()) {
                return Optional.empty();
            }
            Map<String, Object> doc = hits.get(0).source();
            if (doc == null) {
                return Optional.empty();
            }
            return Optional.of(new AssetInfo(
                    str(doc.get("asset_id")),
                    str(doc.get("hostname")),
                    str(doc.get("owner")),
                    str(doc.get("department")),
                    str(doc.get("criticality")),
                    str(doc.get("os")),
                    str(doc.get("location"))
            ));
        } catch (IOException e) {
            log.warn("OpenSearch 资产查询失败 tenant={} host={} ip={}: {}", tenantId, host, ip, e.getMessage());
            return Optional.empty();
        }
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }
}
