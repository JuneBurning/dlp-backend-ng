package com.dlp.platform.soar.repository;

import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Integration;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * PostgreSQL 版 SOAR 存储（design.md §8：playbook/action/integration/job 落关系型）。
 * 激活：{@code dlp.soar.store.provider=jpa}（缺省回落 {@link InMemorySoarStore}）。
 * 幂等 put：按主键 upsert。steps/required_params/config 存 JSON TEXT。
 */
@Component
@ConditionalOnMissingBean(SoarStore.class)
@ConditionalOnProperty(prefix = "dlp.soar.store", name = "provider", havingValue = "jpa")
public class JpaSoarStore implements SoarStore {

    private final PlaybookJpaRepository playbooks;
    private final ActionJpaRepository actions;
    private final IntegrationJpaRepository integrations;
    private final PlaybookRunJpaRepository jobs;
    private final ObjectMapper mapper;

    public JpaSoarStore(PlaybookJpaRepository playbooks, ActionJpaRepository actions,
                        IntegrationJpaRepository integrations, PlaybookRunJpaRepository jobs,
                        ObjectMapper mapper) {
        this.playbooks = playbooks;
        this.actions = actions;
        this.integrations = integrations;
        this.jobs = jobs;
        this.mapper = mapper;
    }

    @Override
    public void putPlaybook(Playbook p) {
        playbooks.save(PlaybookEntity.of(p, mapper));
    }

    @Override
    public Optional<Playbook> findPlaybook(String tenantId, String id) {
        return playbooks.findByTenantIdAndPlaybookId(tenantId, id).map(e -> e.toDomain(mapper));
    }

    @Override
    public void putAction(Action a) {
        actions.save(ActionEntity.of(a, mapper));
    }

    @Override
    public Optional<Action> findAction(String tenantId, String id) {
        return actions.findByTenantIdAndActionId(tenantId, id).map(e -> e.toDomain(mapper));
    }

    @Override
    public void putIntegration(Integration i) {
        integrations.save(IntegrationEntity.of(i, mapper));
    }

    @Override
    public Optional<Integration> findIntegration(String tenantId, String id) {
        return integrations.findByTenantIdAndIntegrationId(tenantId, id).map(e -> e.toDomain(mapper));
    }

    @Override
    public void putJob(PlaybookRun run) {
        jobs.save(PlaybookRunEntity.of(run));
    }

    @Override
    public Optional<PlaybookRun> findJob(String tenantId, String jobId) {
        return jobs.findByTenantIdAndJobId(tenantId, jobId).map(PlaybookRunEntity::toDomain);
    }

    @Override
    public List<PlaybookRun> jobsByTenant(String tenantId) {
        return jobs.findByTenantId(tenantId).stream().map(PlaybookRunEntity::toDomain).toList();
    }
}
