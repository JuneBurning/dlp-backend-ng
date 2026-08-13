package com.dlp.platform.common.storage.milvus;

import com.dlp.platform.common.storage.TenantIdValidator;
import com.dlp.platform.common.storage.VectorHit;
import com.dlp.platform.common.storage.VectorStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.milvus.client.MilvusServiceClient;
import io.milvus.grpc.SearchResults;
import io.milvus.param.MetricType;
import io.milvus.param.R;
import io.milvus.param.dml.InsertParam;
import io.milvus.param.dml.SearchParam;
import io.milvus.response.SearchResultsWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Milvus 实现的向量存储（替代 InMemoryVectorStore，对应 design.md：Milvus 语义检索，Req 10.5）。
 *
 * <p>集合字段：{@code id(VarChar pk), tenant_id(VarChar), vector(FloatVector), metadata(VarChar JSON)}。
 * 检索强制带 {@code tenant_id == "<tenant>"} 表达式过滤（Req 13.1 租户隔离）。
 */
public class MilvusVectorStore implements VectorStore {

    private static final Logger log = LoggerFactory.getLogger(MilvusVectorStore.class);

    static final String F_ID = "id";
    static final String F_TENANT = "tenant_id";
    static final String F_VECTOR = "vector";
    static final String F_META = "metadata";

    private final MilvusServiceClient client;
    private final String collection;
    private final ObjectMapper objectMapper;

    public MilvusVectorStore(MilvusServiceClient client, String collection, ObjectMapper objectMapper) {
        this.client = client;
        this.collection = collection;
        this.objectMapper = objectMapper;
    }

    @Override
    public void upsert(String tenantId, String id, float[] vector, Map<String, Object> metadata) {
        TenantIdValidator.requireNonBlank(tenantId);
        List<Float> vec = new ArrayList<>(vector.length);
        for (float v : vector) {
            vec.add(v);
        }
        List<InsertParam.Field> fields = List.of(
                new InsertParam.Field(F_ID, List.of(id)),
                new InsertParam.Field(F_TENANT, List.of(tenantId)),
                new InsertParam.Field(F_VECTOR, List.of(vec)),
                new InsertParam.Field(F_META, List.of(toJson(metadata))));
        InsertParam param = InsertParam.newBuilder()
                .withCollectionName(collection)
                .withFields(fields)
                .build();
        R<?> r = client.insert(param);
        check(r, "向量写入");
    }

    @Override
    public List<VectorHit> search(String tenantId, float[] queryVector, int topK) {
        TenantIdValidator.requireNonBlank(tenantId);
        List<Float> vec = new ArrayList<>(queryVector.length);
        for (float v : queryVector) {
            vec.add(v);
        }
        SearchParam param = SearchParam.newBuilder()
                .withCollectionName(collection)
                .withMetricType(MetricType.COSINE)
                .withTopK(topK)
                .withVectors(List.of(vec))
                .withVectorFieldName(F_VECTOR)
                .withExpr(F_TENANT + " == \"" + tenantId + "\"")
                .withOutFields(List.of(F_ID, F_META))
                .build();
        R<SearchResults> r = client.search(param);
        check(r, "向量检索");
        SearchResultsWrapper wrapper = new SearchResultsWrapper(r.getData().getResults());
        List<SearchResultsWrapper.IDScore> scores = wrapper.getIDScore(0);
        List<VectorHit> hits = new ArrayList<>();
        for (SearchResultsWrapper.IDScore sc : scores) {
            String id = sc.getStrID();
            Map<String, Object> meta = Map.of();
            Object metaField = sc.getFieldValues().get(F_META);
            if (metaField != null) {
                meta = fromJson(metaField.toString());
            }
            hits.add(new VectorHit(id, sc.getScore(), meta));
        }
        return hits;
    }

    private void check(R<?> r, String op) {
        if (r.getStatus() != R.Status.Success.getCode()) {
            throw new MilvusStoreException(op + "失败: " + r.getMessage());
        }
    }

    private String toJson(Map<String, Object> m) {
        try {
            return objectMapper.writeValueAsString(m == null ? Map.of() : m);
        } catch (Exception e) {
            return "{}";
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> fromJson(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, Map.class);
        } catch (Exception e) {
            return Map.of();
        }
    }
}
