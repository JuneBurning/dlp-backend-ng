package com.dlp.platform.common.crypto;

/**
 * 内存版 KMS（默认兜底）。按 tenantId 派生确定 DEK；available=false 模拟 KMS 不可用（Req 17.6）。
 */
public class InMemoryKmsClient implements KmsClient {

    private volatile boolean available = true;

    public void setAvailable(boolean available) {
        this.available = available;
    }

    @Override
    public byte[] dataKey(String tenantId) {
        if (!available) {
            throw new IllegalStateException("KMS 不可用（模拟）");
        }
        return HashUtil.sha256Hex(tenantId == null ? "default" : tenantId).getBytes();
    }

    @Override
    public boolean available() {
        return available;
    }
}
