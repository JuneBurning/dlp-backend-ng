package com.dlp.platform.investigation.repository;

import com.dlp.platform.common.model.Evidence;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 内存版证据元数据存储（默认兜底）。记录证据登记哈希、WORM 锁状态与完整性受损标记。
 * 激活：{@code dlp.investigation.evidence-store=inmem}（缺省）。
 */
@Component
@ConditionalOnMissingBean(EvidenceStore.class)
@ConditionalOnProperty(prefix = "dlp.investigation", name = "evidence-store", havingValue = "inmem", matchIfMissing = true)
public class InMemoryEvidenceStore implements EvidenceStore {

    private final ConcurrentMap<String, Evidence> byKey = new ConcurrentHashMap<>();
    private final Set<String> compromised = ConcurrentHashMap.newKeySet();
    private volatile boolean registerFailing = false;

    /** 供测试：模拟哈希登记失败（Req 15.5 路径）。 */
    public void setRegisterFailing(boolean failing) {
        this.registerFailing = failing;
    }

    @Override
    public void put(Evidence evidence) {
        if (registerFailing) {
            throw new IllegalStateException("证据哈希登记失败（模拟）");
        }
        byKey.put(key(evidence.tenantId(), evidence.evidenceId()), evidence);
    }

    @Override
    public Optional<Evidence> findById(String tenantId, String evidenceId) {
        return Optional.ofNullable(byKey.get(key(tenantId, evidenceId)));
    }

    @Override
    public boolean exists(String tenantId, String evidenceId) {
        return byKey.containsKey(key(tenantId, evidenceId));
    }

    @Override
    public List<Evidence> findByCase(String tenantId, String caseId) {
        return byKey.values().stream()
                .filter(e -> e.tenantId().equals(tenantId) && e.caseId().equals(caseId))
                .toList();
    }

    @Override
    public void markCompromised(String tenantId, String evidenceId) {
        compromised.add(key(tenantId, evidenceId));
    }

    @Override
    public boolean isCompromised(String tenantId, String evidenceId) {
        return compromised.contains(key(tenantId, evidenceId));
    }

    /** 测试便利：清空。 */
    public void clear() {
        byKey.clear();
        compromised.clear();
        registerFailing = false;
    }

    private static String key(String tenantId, String evidenceId) {
        return tenantId + ":" + evidenceId;
    }
}
