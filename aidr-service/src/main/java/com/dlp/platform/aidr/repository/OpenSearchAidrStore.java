package com.dlp.platform.aidr.repository;

import com.dlp.platform.aidr.domain.AccessLog;
import com.dlp.platform.aidr.domain.AiApp;
import com.dlp.platform.common.storage.opensearch.OpenSearchProperties;
import com.dlp.platform.common.storage.opensearch.OpenSearchStoreException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.FieldValue;
import org.opensearch.client.opensearch._types.SortOrder;
import org.opensearch.client.opensearch._types.mapping.Property;
import org.opensearch.client.opensearch._types.mapping.TypeMapping;
import org.opensearch.client.opensearch._types.query_dsl.BoolQuery;
import org.opensearch.client.opensearch._types.query_dsl.Query;
import org.opensearch.client.opensearch.core.IndexRequest;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.opensearch.client.opensearch.core.search.Hit;
import org.opensearch.client.opensearch.indices.CreateIndexRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenSearch 版 AIDR 存储（design.md §3.10：aidr 访问日志走 ES）。
 * 激活：{@code dlp.aidr.store=opensearch}（需同时 {@code dlp.search.provider=opensearch}
 * 提供 {@link OpenSearchClient}）。AI 应用清单 + 访问日志各落一个索引，
 * 访问日志按 timestamp 倒序检索（与 AidrService 的二次排序幂等）。
 */
@Component
@ConditionalOnMissingBean(AidrStore.class)
@ConditionalOnProperty(prefix = "dlp.aidr", name = "store", havingValue = "opensearch")
public class OpenSearchAidrStore implements AidrStore {

    private static final Logger log = LoggerFactory.getLogger(OpenSearchAidrStore.class);
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final OpenSearchClient client;
    private final String appIndex;
    private final String logIndex;
    private final ObjectMapper mapper;

    public OpenSearchAidrStore(OpenSearchClient client, OpenSearchProperties props, ObjectMapper mapper) {
        this.client = client;
        this.appIndex = props.getAidrAppIndex();
        this.logIndex = props.getAidrAccessLogIndex();
        this.mapper = mapper;
        if (props.isAutoInitIndex()) {
            initAppIndex(this.appIndex);
            initLogIndex(this.logIndex);
        }
        log.info("OpenSearch AIDR 存储就绪 appIndex={} logIndex={}", this.appIndex, this.logIndex);
    }

    @Override
    public void putApp(AiApp app) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("app_id", app.appId());
        doc.put("tenant_id", app.tenantId());
        doc.put("name", app.name());
        doc.put("type", app.type());
        try {
            client.index(new IndexRequest.Builder<Map<String, Object>>()
                    .index(appIndex).id(docId(app.tenantId(), app.appId())).document(doc).build());
        } catch (IOException e) {
            throw new OpenSearchStoreException("登记 AI 应用失败 appId=" + app.appId(), e);
        }
    }

    @Override
    public List<AiApp> findApps(String tenantId) {
        try {
            SearchResponse<Map> resp = client.search(s -> s.index(appIndex)
                    .query(q -> q.bool(new BoolQuery.Builder().filter(term("tenant_id", tenantId)).build()))
                    .size(1000), Map.class);
            List<AiApp> out = new ArrayList<>();
            for (Hit<Map> hit : resp.hits().hits()) {
                if (hit.source() != null) {
                    out.add(toApp(hit.source()));
                }
            }
            return out;
        } catch (IOException e) {
            throw new OpenSearchStoreException("查询 AI 应用失败 tenantId=" + tenantId, e);
        }
    }

    @Override
    public void putLog(AccessLog accessLog) {
        try {
            client.index(new IndexRequest.Builder<Map<String, Object>>()
                    .index(logIndex).id(docId(accessLog.tenantId(), accessLog.logId()))
                    .document(toLogDoc(accessLog)).build());
        } catch (IOException e) {
            throw new OpenSearchStoreException("登记访问日志失败 logId=" + accessLog.logId(), e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<AccessLog> findLogs(String tenantId) {
        try {
            SearchResponse<Map> resp = client.search(s -> s.index(logIndex)
                    .query(q -> q.bool(new BoolQuery.Builder().filter(term("tenant_id", tenantId)).build()))
                    .size(1000).sort(so -> so.field(f -> f.field("timestamp").order(SortOrder.Desc))), Map.class);
            List<AccessLog> out = new ArrayList<>();
            for (Hit<Map> hit : resp.hits().hits()) {
                if (hit.source() != null) {
                    out.add(toLog(hit.source()));
                }
            }
            return out;
        } catch (IOException e) {
            throw new OpenSearchStoreException("查询访问日志失败 tenantId=" + tenantId, e);
        }
    }

    // ---- helpers ----

    private AiApp toApp(Map<String, Object> doc) {
        return new AiApp(str(doc.get("app_id")), str(doc.get("tenant_id")),
                str(doc.get("name")), str(doc.get("type")));
    }

    private Map<String, Object> toLogDoc(AccessLog l) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("log_id", l.logId());
        doc.put("tenant_id", l.tenantId());
        doc.put("app_id", l.appId());
        doc.put("timestamp", l.timestamp() == null ? null : l.timestamp().toString());
        doc.put("fields", l.fields());
        return doc;
    }

    private AccessLog toLog(Map<String, Object> doc) {
        Map<String, Object> fields = doc.get("fields") instanceof Map
                ? (Map<String, Object>) doc.get("fields") : Map.of();
        return new AccessLog(
                str(doc.get("log_id")),
                str(doc.get("tenant_id")),
                str(doc.get("app_id")),
                doc.get("timestamp") == null ? Instant.now() : Instant.parse(str(doc.get("timestamp"))),
                fields);
    }

    private Query term(String field, String value) {
        return Query.of(q -> q.term(t -> t.field(field).value(FieldValue.of(value))));
    }

    private void initAppIndex(String index) {
        try {
            if (client.indices().exists(e -> e.index(index)).value()) {
                return;
            }
            TypeMapping mapping = new TypeMapping.Builder()
                    .properties("app_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("tenant_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("name", Property.of(p -> p.text(t -> t)))
                    .properties("type", Property.of(p -> p.keyword(k -> k)))
                    .build();
            client.indices().create(new CreateIndexRequest.Builder().index(index).mappings(mapping).build());
            log.info("OpenSearch AI 应用索引已创建 index={}", index);
        } catch (IOException e) {
            throw new OpenSearchStoreException("初始化 OpenSearch AI 应用索引失败: " + index, e);
        }
    }

    private void initLogIndex(String index) {
        try {
            if (client.indices().exists(e -> e.index(index)).value()) {
                return;
            }
            TypeMapping mapping = new TypeMapping.Builder()
                    .properties("log_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("tenant_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("app_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("timestamp", Property.of(p -> p.date(d -> d)))
                    .build();
            client.indices().create(new CreateIndexRequest.Builder().index(index).mappings(mapping).build());
            log.info("OpenSearch 访问日志索引已创建 index={}", index);
        } catch (IOException e) {
            throw new OpenSearchStoreException("初始化 OpenSearch 访问日志索引失败: " + index, e);
        }
    }

    private static String docId(String tenantId, String id) {
        return tenantId + ":" + id;
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }
}
