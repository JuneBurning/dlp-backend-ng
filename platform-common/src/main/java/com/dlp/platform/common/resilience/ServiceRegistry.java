package com.dlp.platform.common.resilience;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务实例注册表（Req 18.5）。不健康实例从服务列表摘除。
 */
public class ServiceRegistry {

    private final Set<String> instances = ConcurrentHashMap.newKeySet();

    public void register(String instanceId) {
        instances.add(instanceId);
    }

    public void remove(String instanceId) {
        instances.remove(instanceId);
    }

    public boolean isRegistered(String instanceId) {
        return instances.contains(instanceId);
    }

    public Set<String> registered() {
        return Set.copyOf(instances);
    }

    public void clear() {
        instances.clear();
    }
}
