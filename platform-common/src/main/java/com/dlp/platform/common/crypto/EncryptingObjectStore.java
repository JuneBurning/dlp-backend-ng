package com.dlp.platform.common.crypto;

import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.storage.ObjectStore;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 加密对象存储装饰器（Req 17.3/17.4）。put 时加密、get 时解密；
 * 加密/KMS 失败 → put 抛异常、不落地明文（raw 未写入）。
 * 内部用 InMemoryObjectStore 存储密文；记录 ref→tenantId 以便解密取 DEK。
 */
public class EncryptingObjectStore implements ObjectStore {

    private final ObjectStore raw;
    private final EncryptionService encryption;
    private final Map<String, String> tenantByRef = new ConcurrentHashMap<>();

    /** 默认用内存后端（测试/兜底）。 */
    public EncryptingObjectStore(EncryptionService encryption) {
        this(encryption, new InMemoryObjectStore());
    }

    /** 用指定后端（如 MinioObjectStore）作为密文落地存储，保留静态加密（Req 17.3）。 */
    public EncryptingObjectStore(EncryptionService encryption, ObjectStore delegate) {
        this.encryption = encryption;
        this.raw = delegate;
    }

    @Override
    public String put(String tenantId, String key, byte[] content) {
        byte[] cipher = encryption.encrypt(tenantId, content); // 失败抛异常 → 不落地明文
        String ref = raw.put(tenantId, key, cipher);
        tenantByRef.put(ref, tenantId);
        return ref;
    }

    @Override
    public boolean exists(String objectRef) {
        return raw.exists(objectRef);
    }

    @Override
    public byte[] get(String objectRef) {
        byte[] cipher = raw.get(objectRef);
        if (cipher == null) {
            return null;
        }
        String tenantId = tenantByRef.get(objectRef);
        return encryption.decrypt(tenantId, cipher);
    }

    @Override
    public boolean delete(String objectRef) {
        tenantByRef.remove(objectRef);
        return raw.delete(objectRef);
    }

    /** 供测试：读取落地密文（未解密）。 */
    public byte[] rawCiphertext(String objectRef) {
        return raw.get(objectRef);
    }
}
