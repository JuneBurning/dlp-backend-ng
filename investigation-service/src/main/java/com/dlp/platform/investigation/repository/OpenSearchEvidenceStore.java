package com.dlp.platform.investigation.repository;

import com.dlp.platform.common.model.Evidence;
import com.dlp.platform.common.storage.opensearch.OpenSearchProperties;
import com.dlp.platform.common.storage.opensearch.OpenSearchStoreException;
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
import java.util.Optional;

/**
 * OpenSearch 版证据元数据存储（design.md §3.9：调查依赖 OpenSearch）。
 * 激活：{@code dlp.investigation.evidence-store=opensearch}（需同时 {@code dlp.search.provider=opensearch}
 * 提供 {@link OpenSearchClient}）。证据作为可检索文档落地，受损标记可原位更新（Req 15.2/15.3）。
 */
@Component
@ConditionalOnMissingBean(EvidenceStore.class)
@ConditionalOnProperty(prefix = "dlp.investigation", name = "evidence-store", havingValue = "opensearch")
public class OpenSearchEvidenceStore implements EvidenceStore {

    private static final Logger log = LoggerFactory.getLogger(OpenSearchEvidenceStore.class);

    private final OpenSearchClient client;
    private final String index;

    public OpenSearchEvidenceStore(OpenSearchClient client, OpenSearchProperties props) {
        this.client = client;
        this.index = props.getEvidenceIndex();
        if (props.isAutoInitIndex()) {
            initIndex(client, this.index);
        }
        log.info("OpenSearch 证据存储就绪 index={}", this.index);
    }

    @Override
    public void put(Evidence evidence) {
        try {
            client.index(new IndexRequest.Builder<Map<String, Object>>()
                    .index(index).id(docId(evidence.tenantId(), evidence.evidenceId()))
                    .document(toDoc(evidence, false)).build());
        } catch (IOException e) {
            throw new OpenSearchStoreException("登记证据失败 evidenceId=" + evidence.evidenceId(), e);
        }
    }

    @Override
    public Optional<Evidence> findById(String tenantId, String evidenceId) {
        return getRaw(tenantId, evidenceId).map(this::fromDoc);
    }

    @Override
    public boolean exists(String tenantId, String evidenceId) {
        return getRaw(tenantId, evidenceId).isPresent();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Evidence> findByCase(String tenantId, String caseId) {
        BoolQuery.Builder bool = new BoolQuery.Builder()
                .filter(term("tenant_id", tenantId))
                .filter(term("case_id", caseId));
        try {
            SearchRequest req = new SearchRequest.Builder()
                    .index(index).query(q -> q.bool(bool.build()))
                    .size(1000).sort(s -> s.field(f -> f.field("evidence_id").order(SortOrder.Asc)))
                    .build();
            SearchResponse<Map> resp = client.search(req, Map.class);
            List<Evidence> out = new ArrayList<>();
            for (Hit<Map> hit : resp.hits().hits()) {
                if (hit.source() != null) {
                    out.add(fromDoc(hit.source()));
                }
            }
            return out;
        } catch (IOException e) {
            throw new OpenSearchStoreException("按案件查询证据失败 caseId=" + caseId, e);
        }
    }

    @Override
    public void markCompromised(String tenantId, String evidenceId) {
        String id = docId(tenantId, evidenceId);
        try {
            Optional<Map<String, Object>> raw = getRaw(tenantId, evidenceId);
            if (raw.isEmpty()) {
                return;
            }
            Map<String, Object> doc = new LinkedHashMap<>(raw.get());
            doc.put("compromised", true);
            client.index(new IndexRequest.Builder<Map<String, Object>>()
                    .index(index).id(id).document(doc).build());
        } catch (IOException e) {
            throw new OpenSearchStoreException("标记证据受损失败 evidenceId=" + evidenceId, e);
        }
    }

    @Override
    public boolean isCompromised(String tenantId, String evidenceId) {
        return getRaw(tenantId, evidenceId)
                .map(doc -> Boolean.TRUE.equals(doc.get("compromised")))
                .orElse(false);
    }

    // ---- helpers ----

    @SuppressWarnings("unchecked")
    private Optional<Map<String, Object>> getRaw(String tenantId, String evidenceId) {
        try {
            var resp = client.get(g -> g.index(index).id(docId(tenantId, evidenceId)), Map.class);
            if (!resp.found() || resp.source() == null) {
                return Optional.empty();
            }
            return Optional.of((Map<String, Object>) resp.source());
        } catch (IOException e) {
            throw new OpenSearchStoreException("查询证据失败 evidenceId=" + evidenceId, e);
        }
    }

    private Map<String, Object> toDoc(Evidence e, boolean compromised) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("evidence_id", e.evidenceId());
        doc.put("case_id", e.caseId());
        doc.put("tenant_id", e.tenantId());
        doc.put("object_ref", e.objectRef());
        doc.put("hash", e.hash());
        doc.put("worm_locked", e.wormLocked());
        doc.put("retention_expiry", e.retentionExpiry() == null ? null : e.retentionExpiry().toString());
        doc.put("compromised", compromised);
        return doc;
    }

    private Evidence fromDoc(Map<String, Object> doc) {
        return new Evidence(
                str(doc.get("evidence_id")),
                str(doc.get("case_id")),
                str(doc.get("tenant_id")),
                str(doc.get("object_ref")),
                str(doc.get("hash")),
                bool(doc.get("worm_locked")),
                doc.get("retention_expiry") == null ? null : Instant.parse(str(doc.get("retention_expiry"))));
    }

    private Query term(String field, String value) {
        return Query.of(q -> q.term(t -> t.field(field).value(FieldValue.of(value))));
    }

    private void initIndex(OpenSearchClient client, String index) {
        try {
            boolean exists = client.indices().exists(e -> e.index(index)).value();
            if (exists) {
                return;
            }
            TypeMapping mapping = new TypeMapping.Builder()
                    .properties("evidence_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("case_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("tenant_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("object_ref", Property.of(p -> p.keyword(k -> k)))
                    .properties("hash", Property.of(p -> p.keyword(k -> k)))
                    .properties("worm_locked", Property.of(p -> p.boolean_(b -> b)))
                    .properties("retention_expiry", Property.of(p -> p.date(d -> d)))
                    .properties("compromised", Property.of(p -> p.boolean_(b -> b)))
                    .build();
            client.indices().create(new CreateIndexRequest.Builder().index(index).mappings(mapping).build());
            log.info("OpenSearch 证据索引已创建 index={}", index);
        } catch (IOException e) {
            throw new OpenSearchStoreException("初始化 OpenSearch 证据索引失败: " + index, e);
        }
    }

    private static String docId(String tenantId, String evidenceId) {
        return tenantId + ":" + evidenceId;
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static boolean bool(Object o) {
        if (o instanceof Boolean b) {
            return b;
        }
        return o != null && Boolean.parseBoolean(o.toString());
    }
}
