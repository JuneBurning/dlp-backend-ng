package com.dlp.platform.common.crypto;

/**
 * 内存版静态加密服务（默认兜底）。
 * 用 DEK 做异或演示加解密契约（真实实现用 AES-GCM）。
 * KMS 不可用或 encryptionFailing 时拒绝加解密（Req 17.4/17.6）。
 */
public class InMemoryEncryptionService implements EncryptionService {

    private final KmsClient kms;
    private volatile boolean encryptionFailing = false;

    public InMemoryEncryptionService(KmsClient kms) {
        this.kms = kms;
    }

    public void setEncryptionFailing(boolean failing) {
        this.encryptionFailing = failing;
    }

    @Override
    public byte[] encrypt(String tenantId, byte[] plaintext) {
        if (!kms.available()) {
            throw new IllegalStateException("KMS 不可用，拒绝加密（Req 17.6）");
        }
        if (encryptionFailing) {
            throw new IllegalStateException("加密失败（模拟），中止写入、不落地明文（Req 17.4）");
        }
        byte[] key = kms.dataKey(tenantId);
        return xor(plaintext, key);
    }

    @Override
    public byte[] decrypt(String tenantId, byte[] ciphertext) {
        if (!kms.available()) {
            throw new IllegalStateException("KMS 不可用，拒绝解密（Req 17.6）");
        }
        if (encryptionFailing) {
            throw new IllegalStateException("解密失败（模拟）");
        }
        byte[] key = kms.dataKey(tenantId);
        return xor(ciphertext, key);
    }

    @Override
    public boolean enabled() {
        return kms.available();
    }

    private static byte[] xor(byte[] data, byte[] key) {
        if (data == null) {
            return new byte[0];
        }
        byte[] out = new byte[data.length];
        for (int i = 0; i < data.length; i++) {
            out[i] = (byte) (data[i] ^ key[i % key.length]);
        }
        return out;
    }
}
