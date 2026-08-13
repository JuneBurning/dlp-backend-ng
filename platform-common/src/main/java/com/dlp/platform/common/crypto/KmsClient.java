package com.dlp.platform.common.crypto;

/**
 * 密钥管理服务接缝（Vault/KMS 抽象，Req 17.5/17.6）。
 * 密钥不得明文持久化；KMS 不可用或获取失败时拒绝相关加解密。
 */
public interface KmsClient {

    /** 获取数据加密密钥（DEK）。失败抛异常（Req 17.6）。 */
    byte[] dataKey(String tenantId);

    /** KMS 是否可用。 */
    boolean available();
}
