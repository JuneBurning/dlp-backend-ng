package com.dlp.platform.common.storage;

/**
 * 对象存储接缝（MinIO/S3 抽象）。用于证据、录屏、附件、报表导出等大文件。
 * 抽象接缝：内存实现为默认兜底，真实实现对接 MinIO（S3 兼容 + WORM 对象锁，Req 15）。
 */
public interface ObjectStore {

    /** 存入对象，返回 objectRef（可用于后续引用）。 */
    String put(String tenantId, String key, byte[] content);

    /** 对象是否存在。 */
    boolean exists(String objectRef);

    /** 读取对象内容。 */
    byte[] get(String objectRef);

    /** 删除对象（WORM 锁定的对象由 EvidenceService 拦截，此处不强制）。 */
    boolean delete(String objectRef);
}
