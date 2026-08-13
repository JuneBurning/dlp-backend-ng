package com.dlp.platform.common.storage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存版向量存储。默认兜底实现（无 Milvus 环境与测试用）。按 tenantId 隔离，余弦相似度。
 */
public class InMemoryVectorStore implements VectorStore {

    private record Entry(String id, float[] vector, Map<String, Object> metadata) {
    }

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<Entry>> byTenant = new ConcurrentHashMap<>();

    @Override
    public void upsert(String tenantId, String id, float[] vector, Map<String, Object> metadata) {
        byTenant.computeIfAbsent(tenantId, t -> new CopyOnWriteArrayList<>())
                .removeIf(e -> e.id().equals(id));
        byTenant.get(tenantId).add(new Entry(id, vector, metadata == null ? Map.of() : Map.copyOf(metadata)));
    }

    @Override
    public List<VectorHit> search(String tenantId, float[] queryVector, int topK) {
        List<Entry> entries = byTenant.getOrDefault(tenantId, new CopyOnWriteArrayList<>());
        List<VectorHit> hits = new ArrayList<>();
        for (Entry e : entries) {
            hits.add(new VectorHit(e.id(), cosine(queryVector, e.vector()), e.metadata()));
        }
        hits.sort(Comparator.comparingDouble(VectorHit::similarity).reversed());
        return hits.stream().limit(topK).toList();
    }

    private static double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length || a.length == 0) {
            return 0.0;
        }
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            na += a[i] * a[i];
            nb += b[i] * b[i];
        }
        if (na == 0 || nb == 0) {
            return 0.0;
        }
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    public void clear() {
        byTenant.clear();
    }
}
