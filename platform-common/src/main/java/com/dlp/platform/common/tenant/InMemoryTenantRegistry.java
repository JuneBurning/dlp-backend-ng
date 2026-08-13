package com.dlp.platform.common.tenant;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版租户注册表（默认兜底）。
 */
public class InMemoryTenantRegistry implements TenantRegistry {

    private final Set<String> tenants = ConcurrentHashMap.newKeySet();

    @Override
    public void register(String tenantId) {
        if (tenantId != null && !tenantId.isBlank()) {
            tenants.add(tenantId);
        }
    }

    @Override
    public boolean exists(String tenantId) {
        return tenantId != null && tenants.contains(tenantId);
    }

    public void clear() {
        tenants.clear();
    }
}
