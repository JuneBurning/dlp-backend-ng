package com.dlp.platform.common.storage;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版对象存储。默认兜底实现（无 MinIO 环境与测试用）。按 objectRef 索引。
 */
public class InMemoryObjectStore implements ObjectStore {

    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();

    @Override
    public String put(String tenantId, String key, byte[] content) {
        TenantIdValidator.requireNonBlank(tenantId);
        String ref = ref(tenantId, key);
        objects.put(ref, content == null ? new byte[0] : content);
        return ref;
    }

    @Override
    public boolean exists(String objectRef) {
        return objectRef != null && objects.containsKey(objectRef);
    }

    @Override
    public byte[] get(String objectRef) {
        return objects.get(objectRef);
    }

    @Override
    public boolean delete(String objectRef) {
        return objects.remove(objectRef) != null;
    }

    private static String ref(String tenantId, String key) {
        return tenantId + "/" + key;
    }

    public void clear() {
        objects.clear();
    }

    public int count() {
        return objects.size();
    }
}
