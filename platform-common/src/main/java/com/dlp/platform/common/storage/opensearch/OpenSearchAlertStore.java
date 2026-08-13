package com.dlp.platform.common.storage.opensearch;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.api.PageRequest;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.storage.AlertQuery;
import com.dlp.platform.common.storage.AlertStore;
import com.dlp.platform.common.storage.TenantIdValidator;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.FieldValue;
import org.opensearch.client.opensearch._types.SortOrder;
import org.opensearch.client.opensearch._types.query_dsl.BoolQuery;
import org.opensearch.client.opensearch._types.query_dsl.Query;
import org.opensearch.client.opensearch.core.GetResponse;
import org.opensearch.client.opensearch.core.IndexRequest;
import org.opensearch.client.opensearch.core.SearchRequest;
import org.opensearch.client.opensearch.core.SearchResponse;
import org.opensearch.client.opensearch.core.search.Hit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * OpenSearch 实现的告警存储（替代 InMemoryAlertStore，对应 design.md：ES 负责告警检索）。
 *
 * <p>文档 id = {@code tenantId:alertId}（幂等 upsert + 租户隔离）；所有检索强制带
 * {@code term tenant_id} 过滤（Req 13.1 租户隔离）。全文关键词对 rule_id/domain 做 match。
 */
public class OpenSearchAlertStore implements AlertStore {

    private static final Logger log = LoggerFactory.getLogger(OpenSearchAlertStore.class);

    private final OpenSearchClient client;
    private final String index;

    public OpenSearchAlertStore(OpenSearchClient client, String index) {
        this.client = client;
        this.index = index;
    }

    @Override
    public void persist(Alert alert) {
        TenantIdValidator.requireNonBlank(alert.tenantId());
        Map<String, Object> doc = toDoc(alert);
        try {
            IndexRequest<Map<String, Object>> req = new IndexRequest.Builder<Map<String, Object>>()
                    .index(index)
                    .id(docId(alert.tenantId(), alert.alertId()))
                    .document(doc)
                    .refresh(org.opensearch.client.opensearch._types.Refresh.True)
                    .build();
            client.index(req);
            log.debug("OpenSearch 持久化告警 tenantId={} alertId={}", alert.tenantId(), alert.alertId());
        } catch (IOException e) {
            throw new OpenSearchStoreException("持久化告警失败: " + alert.alertId(), e);
        }
    }

    @Override
    public Page<Alert> search(String tenantId, AlertQuery query, PageRequest page) {
        TenantIdValidator.requireNonBlank(tenantId);
        List<Query> filters = new ArrayList<>();
        filters.add(termQuery("tenant_id", tenantId));
        if (query.domain() != null && !query.domain().isBlank()) {
            filters.add(termQuery("domain", query.domain()));
        }
        if (query.severity() != null) {
            filters.add(termQuery("severity", query.severity().getCode()));
        }
        if (query.status() != null) {
            filters.add(termQuery("status", query.status().getCode()));
        }
        if (query.ruleId() != null && !query.ruleId().isBlank()) {
            filters.add(termQuery("rule_id", query.ruleId()));
        }
        BoolQuery.Builder bool = new BoolQuery.Builder().filter(filters);
        if (query.text() != null && !query.text().isBlank()) {
            bool.must(m -> m.multiMatch(mm -> mm.query(query.text()).fields("rule_id", "domain")));
        }
        try {
            SearchRequest req = new SearchRequest.Builder()
                    .index(index)
                    .query(q -> q.bool(bool.build()))
                    .from((int) page.offset())
                    .size(page.getSize())
                    .sort(s -> s.field(f -> f.field("alert_id.keyword").order(SortOrder.Asc)))
                    .build();
            SearchResponse<Map> resp = client.search(req, Map.class);
            long total = resp.hits().total() == null ? 0 : resp.hits().total().value();
            List<Alert> data = new ArrayList<>();
            for (Hit<Map> hit : resp.hits().hits()) {
                data.add(fromDoc(hit.source()));
            }
            return Page.of(data, total, page);
        } catch (IOException e) {
            throw new OpenSearchStoreException("告警检索失败", e);
        }
    }

    @Override
    public Optional<Alert> findById(String tenantId, String alertId) {
        try {
            GetResponse<Map> resp = client.get(g -> g.index(index).id(docId(tenantId, alertId)), Map.class);
            if (!resp.found() || resp.source() == null) {
                return Optional.empty();
            }
            return Optional.of(fromDoc(resp.source()));
        } catch (IOException e) {
            throw new OpenSearchStoreException("按 id 查询告警失败: " + alertId, e);
        }
    }

    @Override
    public List<Alert> findByIds(String tenantId, List<String> alertIds) {
        List<Alert> result = new ArrayList<>();
        for (String id : alertIds) {
            findById(tenantId, id).ifPresent(result::add);
        }
        return result;
    }

    @Override
    public boolean updateStatus(String tenantId, String alertId, AlertStatus newStatus) {
        Optional<Alert> existing = findById(tenantId, alertId);
        if (existing.isEmpty()) {
            return false;
        }
        Alert a = existing.get();
        Alert updated = new Alert(a.alertId(), a.tenantId(), a.ruleId(), a.severity(),
                a.riskScore(), a.relatedEventIds(), newStatus, a.domain());
        persist(updated);
        return true;
    }

    // ---- helpers ----

    private Query termQuery(String field, String value) {
        return Query.of(q -> q.term(t -> t.field(field).value(FieldValue.of(value))));
    }

    private Map<String, Object> toDoc(Alert a) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("alert_id", a.alertId());
        doc.put("tenant_id", a.tenantId());
        doc.put("rule_id", a.ruleId());
        doc.put("severity", a.severity().getCode());
        doc.put("risk_score", a.riskScore());
        doc.put("related_event_ids", a.relatedEventIds());
        doc.put("status", a.status().getCode());
        doc.put("domain", a.domain());
        return doc;
    }

    @SuppressWarnings("unchecked")
    private Alert fromDoc(Map<String, Object> doc) {
        String alertId = str(doc.get("alert_id"));
        String tenantId = str(doc.get("tenant_id"));
        String ruleId = str(doc.get("rule_id"));
        AlertSeverity severity = doc.get("severity") == null
                ? AlertSeverity.MEDIUM : AlertSeverity.fromCode(str(doc.get("severity")));
        double riskScore = doc.get("risk_score") == null ? 0d
                : ((Number) doc.get("risk_score")).doubleValue();
        List<String> related = doc.get("related_event_ids") instanceof List
                ? (List<String>) doc.get("related_event_ids") : List.of();
        AlertStatus status = doc.get("status") == null
                ? AlertStatus.NEW : AlertStatus.fromCode(str(doc.get("status")));
        String domain = str(doc.get("domain"));
        return new Alert(alertId, tenantId, ruleId, severity, riskScore, related, status, domain);
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static String docId(String tenantId, String alertId) {
        return tenantId + ":" + alertId;
    }
}
