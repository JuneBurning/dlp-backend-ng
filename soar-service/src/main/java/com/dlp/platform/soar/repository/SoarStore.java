package com.dlp.platform.soar.repository;

import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Integration;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.domain.PlaybookRun;

import java.util.List;
import java.util.Optional;

/**
 * SOAR 统一存储接缝（design.md §8: playbook/action/integration/job）。内存实现为默认兜底（测试），
 * 真实实现对接 PostgreSQL（dlp.soar.store.provider=jpa）。按 tenantId 隔离（Req 13.1）。
 */
public interface SoarStore {

    void putPlaybook(Playbook p);

    Optional<Playbook> findPlaybook(String tenantId, String id);

    void putAction(Action a);

    Optional<Action> findAction(String tenantId, String id);

    void putIntegration(Integration i);

    Optional<Integration> findIntegration(String tenantId, String id);

    void putJob(PlaybookRun run);

    Optional<PlaybookRun> findJob(String tenantId, String jobId);

    List<PlaybookRun> jobsByTenant(String tenantId);
}
