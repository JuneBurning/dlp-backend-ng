package com.dlp.platform.common.storage.opensearch;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.EventQuery;
import com.dlp.platform.common.storage.EventSearchStore;
import com.dlp.platform.common.storage.EventSink;
import com.dlp.platform.common.storage.RetentionStore;
import com.dlp.platform.common.storage.TenantIdValidator;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.FieldValue;
import org.opensearch.client.opensearch._types.SortOrder;
import org.opensearch.client.opensearch._types.query_dsl.BoolQuery;
import org.opensearch.client.opensearch._types.query_dsl.Query;
import org.opensearch.client.opensearch.core.CountResponse;
import org.opensearch.client.opensearch.core.DeleteByQueryResponse;
import org.opensearch.client.opensearch.core.GetResponse;
import org.opensearch.client.opensearch.core.IndexRequest;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.opensearch.client.opensearch.core.UpdateByQueryResponse;
import org.opensearch.client.opensearch.core.search.Hit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * OpenSearch 实现的遥测事件存储（EventSink 写入 + EventSearchStore 检索）。
 * 对应 design.md：ES/OpenSearch 负责日志检索/调查。文档 id = {@code tenantId:eventId}，
 * 所有检索强制带 {@code term tenant_id}（Req 13.1）。
 */
public class OpenSearchEventStore implements EventSink, EventSearchStore, RetentionStore {

    private static final Logger log = LoggerFactory.getLogger(OpenSearchEventStore.class);

    private final OpenSearchClient client;
    private final String index;

    public OpenSearchEventStore(OpenSearchClient client, String index) {
        this.client = client;
        this.index = index;
    }

    /** 包内测试访问（refresh 索引等）。 */
    OpenSearchClient getClientForTest() {
        return client;
    }

    @Override
    public boolean persist(TelemetryEvent event) {
        TenantIdValidator.requireNonBlank(event.tenantId());
        try {
            IndexRequest<Map<String, Object>> req = new IndexRequest.Builder<Map<String, Object>>()
                    .index(index)
                    .id(docId(event.tenantId(), event.eventId()))
                    .document(toDoc(event))
                    .build();
            client.index(req);
            return true;
        } catch (IOException e) {
            log.warn("OpenSearch 事件落地失败 eventId={}: {}", event.eventId(), e.getMessage());
            return false;
        }
    }

    @Override
    public Page<TelemetryEvent> search(String tenantId, EventQuery query, PageRequest page) {
        TenantIdValidator.requireNonBlank(tenantId);
        List<Query> filters = new ArrayList<>();
        filters.add(term("tenant_id", tenantId));
        if (query.channel() != null) {
            filters.add(term("channel", query.channel().getCode()));
        }
        BoolQuery.Builder bool = new BoolQuery.Builder().filter(filters);
        if (query.from() != null || query.to() != null) {
            bool.filter(f -> f.range(r -> {
                r.field("timestamp");
                if (query.from() != null) {
                    r.gte(org.opensearch.client.json.JsonData.of(query.from().toString()));
                }
                if (query.to() != null) {
                    r.lte(org.opensearch.client.json.JsonData.of(query.to().toString()));
                }
                return r;
            }));
        }
        if (query.text() != null && !query.text().isBlank()) {
            bool.must(m -> m.queryString(qs -> qs.query("*" + query.text() + "*")));
        }
        try {
            SearchRequest req = new SearchRequest.Builder()
                    .index(index)
                    .query(q -> q.bool(bool.build()))
                    .from((int) page.offset())
                    .size(page.getSize())
                    .sort(s -> s.field(f -> f.field("timestamp").order(SortOrder.Desc)))
                    .build();
            SearchResponse<Map> resp = client.search(req, Map.class);
            long total = resp.hits().total() == null ? 0 : resp.hits().total().value();
            List<TelemetryEvent> data = new ArrayList<>();
            for (Hit<Map> hit : resp.hits().hits()) {
                data.add(fromDoc(hit.source()));
            }
            return Page.of(data, total, page);
        } catch (IOException e) {
            throw new OpenSearchStoreException("事件检索失败", e);
        }
    }

    @Override
    public Optional<TelemetryEvent> findById(String tenantId, String eventId) {
        try {
            GetResponse<Map> resp = client.get(g -> g.index(index).id(docId(tenantId, eventId)), Map.class);
            if (!resp.found() || resp.source() == null) {
                return Optional.empty();
            }
            return Optional.of(fromDoc(resp.source()));
        } catch (IOException e) {
            throw new OpenSearchStoreException("按 id 查询事件失败: " + eventId, e);
        }
    }

    // ---- helpers ----

    private Query term(String field, String value) {
        return Query.of(q -> q.term(t -> t.field(field).value(FieldValue.of(value))));
    }

    private Map<String, Object> toDoc(TelemetryEvent e) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("event_id", e.eventId());
        doc.put("tenant_id", e.tenantId());
        doc.put("channel", e.channel().getCode());
        doc.put("timestamp", e.timestamp().toString());
        if (e.source() != null) {
            Map<String, Object> src = new LinkedHashMap<>();
            src.put("agent_id", e.source().agentId());
            src.put("host", e.source().host());
            src.put("user", e.source().user());
            src.put("ip", e.source().ip());
            doc.put("source", src);
        }
        doc.put("payload", e.payload());
        doc.put("labels", e.labels());
        doc.put("tier", "hot");
        return doc;
    }

    @SuppressWarnings("unchecked")
    private TelemetryEvent fromDoc(Map<String, Object> doc) {
        String eventId = str(doc.get("event_id"));
        String tenantId = str(doc.get("tenant_id"));
        Channel channel = doc.get("channel") == null ? Channel.FILE : Channel.fromCode(str(doc.get("channel")));
        Instant ts = doc.get("timestamp") == null ? Instant.now() : Instant.parse(str(doc.get("timestamp")));
        TelemetryEvent.EventSource source = new TelemetryEvent.EventSource(null, null, null, null);
        if (doc.get("source") instanceof Map<?, ?> sm) {
            source = new TelemetryEvent.EventSource(
                    str(sm.get("agent_id")), str(sm.get("host")), str(sm.get("user")), str(sm.get("ip")));
        }
        Map<String, Object> payload = doc.get("payload") instanceof Map
                ? (Map<String, Object>) doc.get("payload") : Map.of();
        Map<String, String> labels = new LinkedHashMap<>();
        if (doc.get("labels") instanceof Map<?, ?> lm) {
            lm.forEach((k, v) -> labels.put(String.valueOf(k), String.valueOf(v)));
        }
        return new TelemetryEvent(eventId, tenantId, channel, ts, source, payload, labels);
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static String docId(String tenantId, String eventId) {
        return tenantId + ":" + eventId;
    }

    // ---- RetentionStore 实现（design.md §6.5 清理/降冷）----

    @Override
    public long purgeOlderThan(String tenantId, Instant cutoff) {
        TenantIdValidator.requireNonBlank(tenantId);
        try {
            DeleteByQueryResponse resp = client.deleteByQuery(d -> d
                    .index(index).query(olderThanQuery(tenantId, cutoff)));
            Long deleted = resp.deleted();
            return deleted == null ? 0 : deleted;
        } catch (IOException e) {
            throw new OpenSearchStoreException("清理超期事件失败 tenantId=" + tenantId, e);
        }
    }

    @Override
    public long countOlderThan(String tenantId, Instant cutoff) {
        TenantIdValidator.requireNonBlank(tenantId);
        try {
            CountResponse resp = client.count(c -> c.index(index).query(olderThanQuery(tenantId, cutoff)));
            return resp.count();
        } catch (IOException e) {
            throw new OpenSearchStoreException("统计超期事件失败 tenantId=" + tenantId, e);
        }
    }

    @Override
    public long migrateOlderThan(String tenantId, Instant cutoff, String targetTier) {
        TenantIdValidator.requireNonBlank(tenantId);
        try {
            UpdateByQueryResponse resp = client.updateByQuery(u -> u
                    .index(index).query(olderThanQuery(tenantId, cutoff))
                    .script(s -> s.inline(i -> i
                            .source("ctx._source.tier = params.tier")
                            .params("tier", org.opensearch.client.json.JsonData.of(targetTier)))));
            Long updated = resp.updated();
            return updated == null ? 0 : updated;
        } catch (IOException e) {
            throw new OpenSearchStoreException("迁移事件降冷失败 tenantId=" + tenantId, e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public String tierOf(String tenantId, String eventId) {
        try {
            var resp = client.get(g -> g.index(index).id(docId(tenantId, eventId)), Map.class);
            if (!resp.found() || resp.source() == null) {
                return "hot";
            }
            Object tier = ((Map<String, Object>) resp.source()).get("tier");
            return tier == null ? "hot" : tier.toString();
        } catch (IOException e) {
            throw new OpenSearchStoreException("查询事件分层失败 eventId=" + eventId, e);
        }
    }

    @Override
    public long countByTier(String tenantId, String tier) {
        TenantIdValidator.requireNonBlank(tenantId);
        try {
            CountResponse resp = client.count(c -> c.index(index).query(q -> q.bool(b -> b
                    .filter(term("tenant_id", tenantId))
                    .filter(term("tier", tier == null ? "hot" : tier)))));
            return resp.count();
        } catch (IOException e) {
            throw new OpenSearchStoreException("按层统计事件失败 tenantId=" + tenantId, e);
        }
    }

    /** 构造 tenant + timestamp<cutoff 过滤查询（复用 search 的 range 模式）。 */
    private Query olderThanQuery(String tenantId, Instant cutoff) {
        return Query.of(q -> q.bool(b -> b
                .filter(term("tenant_id", tenantId))
                .filter(f -> f.range(r -> r.field("timestamp")
                        .lt(org.opensearch.client.json.JsonData.of(cutoff.toString()))))));
    }
}
