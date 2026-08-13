package com.dlp.platform.soar.repository;

import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Integration;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存版 SOAR 存储（默认兜底）。无 PostgreSQL 时使用；测试直接实例化。
 * 由 {@code dlp.soar.store.provider} 缺省（inmem/matchIfMissing）激活，与 {@link JpaSoarStore} 互斥。
 */
@Component
@ConditionalOnMissingBean(SoarStore.class)
@ConditionalOnProperty(prefix = "dlp.soar.store", name = "provider", havingValue = "inmem", matchIfMissing = true)
public class InMemorySoarStore implements SoarStore {

    private final ConcurrentHashMap<String, Playbook> playbooks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Action> actions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Integration> integrations = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, PlaybookRun> jobs = new ConcurrentHashMap<>();

    @Override
    public void putPlaybook(Playbook p) {
        playbooks.put(key(p.tenantId(), p.playbookId()), p);
    }

    @Override
    public Optional<Playbook> findPlaybook(String tenantId, String id) {
        return Optional.ofNullable(playbooks.get(key(tenantId, id)));
    }

    @Override
    public void putAction(Action a) {
        actions.put(key(a.tenantId(), a.actionId()), a);
    }

    @Override
    public Optional<Action> findAction(String tenantId, String id) {
        return Optional.ofNullable(actions.get(key(tenantId, id)));
    }

    @Override
    public void putIntegration(Integration i) {
        integrations.put(key(i.tenantId(), i.integrationId()), i);
    }

    @Override
    public Optional<Integration> findIntegration(String tenantId, String id) {
        return Optional.ofNullable(integrations.get(key(tenantId, id)));
    }

    @Override
    public void putJob(PlaybookRun run) {
        jobs.put(key(run.tenantId(), run.jobId()), run);
    }

    @Override
    public Optional<PlaybookRun> findJob(String tenantId, String jobId) {
        return Optional.ofNullable(jobs.get(key(tenantId, jobId)));
    }

    @Override
    public List<PlaybookRun> jobsByTenant(String tenantId) {
        return jobs.values().stream().filter(j -> j.tenantId().equals(tenantId)).toList();
    }

    public void clear() {
        playbooks.clear();
        actions.clear();
        integrations.clear();
        jobs.clear();
    }

    private static String key(String tenantId, String id) {
        return tenantId + ":" + id;
    }
}
