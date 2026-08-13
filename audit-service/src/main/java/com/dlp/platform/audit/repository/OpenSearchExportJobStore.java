package com.dlp.platform.audit.repository;

import com.dlp.platform.common.storage.opensearch.OpenSearchProperties;
import com.dlp.platform.common.storage.opensearch.OpenSearchStoreException;
import org.opensearch.client.opensearch.OpenSearchClient;
import org.opensearch.client.opensearch._types.mapping.Property;
import org.opensearch.client.opensearch._types.mapping.TypeMapping;
import org.opensearch.client.opensearch.core.IndexRequest;
import org.opensearch.client.opensearch.core.GetResponse;
import org.opensearch.client.opensearch.indices.CreateIndexRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * OpenSearch 版导出任务存储（design.md §3.3：审计依赖 OpenSearch）。
 * 激活：{@code dlp.audit.export-store=opensearch}（需同时 {@code dlp.search.provider=opensearch}
 * 以提供 {@link OpenSearchClient}）。导出任务作为可检索的审计文档落地，状态可随 jobId 原位更新。
 */
@Component
@ConditionalOnMissingBean(ExportJobStore.class)
@ConditionalOnProperty(prefix = "dlp.audit", name = "export-store", havingValue = "opensearch")
public class OpenSearchExportJobStore implements ExportJobStore {

    private static final Logger log = LoggerFactory.getLogger(OpenSearchExportJobStore.class);

    private final OpenSearchClient client;
    private final String index;

    public OpenSearchExportJobStore(OpenSearchClient client, OpenSearchProperties props) {
        this.client = client;
        this.index = props.getExportJobIndex();
        if (props.isAutoInitIndex()) {
            initIndex(client, this.index);
        }
        log.info("OpenSearch 导出任务存储就绪 index={}", this.index);
    }

    @Override
    public String create(String tenantId, String channel) {
        String jobId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("job_id", jobId);
        doc.put("tenant_id", tenantId);
        doc.put("channel", channel);
        doc.put("status", "pending");
        doc.put("created_at", now.toString());
        try {
            IndexRequest<Map<String, Object>> req = new IndexRequest.Builder<Map<String, Object>>()
                    .index(index).id(jobId).document(doc).build();
            client.index(req);
            return jobId;
        } catch (IOException e) {
            throw new OpenSearchStoreException("创建导出任务失败 channel=" + channel, e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public Optional<ExportJob> get(String jobId) {
        try {
            GetResponse<Map> resp = client.get(g -> g.index(index).id(jobId), Map.class);
            if (!resp.found() || resp.source() == null) {
                return Optional.empty();
            }
            Map<String, Object> doc = resp.source();
            return Optional.of(new ExportJob(
                    str(doc.get("job_id")),
                    str(doc.get("tenant_id")),
                    str(doc.get("channel")),
                    str(doc.get("status")),
                    doc.get("created_at") == null ? null : Instant.parse(str(doc.get("created_at")))));
        } catch (IOException e) {
            throw new OpenSearchStoreException("查询导出任务失败 jobId=" + jobId, e);
        }
    }

    private void initIndex(OpenSearchClient client, String index) {
        try {
            boolean exists = client.indices().exists(e -> e.index(index)).value();
            if (exists) {
                return;
            }
            TypeMapping mapping = new TypeMapping.Builder()
                    .properties("job_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("tenant_id", Property.of(p -> p.keyword(k -> k)))
                    .properties("channel", Property.of(p -> p.keyword(k -> k)))
                    .properties("status", Property.of(p -> p.keyword(k -> k)))
                    .properties("created_at", Property.of(p -> p.date(d -> d)))
                    .build();
            client.indices().create(new CreateIndexRequest.Builder().index(index).mappings(mapping).build());
            log.info("OpenSearch 导出任务索引已创建 index={}", index);
        } catch (IOException e) {
            throw new OpenSearchStoreException("初始化 OpenSearch 导出任务索引失败: " + index, e);
        }
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }
}
