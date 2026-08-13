package com.dlp.platform.common.crypto;

/**
 * 静态加密服务（Req 17.3/17.4）。对存储层与对象存储落地数据加密；
 * 加密失败时中止写入、不落地明文；KMS 不可用时拒绝加解密。
 */
public interface EncryptionService {

    /** 加密明文为密文。 */
    byte[] encrypt(String tenantId, byte[] plaintext);

    /** 解密密文为明文。 */
    byte[] decrypt(String tenantId, byte[] ciphertext);

    /** 是否启用（未配置 KMS 时返回 false，按明文处理）。 */
    boolean enabled();
}
