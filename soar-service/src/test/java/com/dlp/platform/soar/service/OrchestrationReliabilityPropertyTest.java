package com.dlp.platform.soar.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.soar.api.TriggerPlaybookRequest;
import com.dlp.platform.soar.api.TriggerResult;
import com.dlp.platform.soar.config.SoarProperties;
import com.dlp.platform.soar.domain.Action;
import com.dlp.platform.soar.domain.Playbook;
import com.dlp.platform.soar.repository.InMemoryIdempotencyStore;
import com.dlp.platform.soar.repository.InMemorySoarStore;
import com.dlp.platform.soar.repository.SoarStore;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.From;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.Size;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Property 6：编排可靠性（Req 8.8）。
 * 任意触发的 Playbook_Run 最终状态必属于 {completed, failed, compensated}（不存在悬挂中间态）。
 */
class OrchestrationReliabilityPropertyTest {

    @Provide
    Arbitrary<Action> actions() {
        return Arbitraries.integers().between(0, 6).flatMap(fn ->
                Arbitraries.strings().alpha().ofLength(5).map(name ->
                        new Action("act-" + name, "t1", name, List.of(), fn, fn >= 5)));
    }

    @Property(tries = 100)
    void playbookRunAlwaysReachesTerminalState(
            @ForAll @Size(max = 5) List<@From("actions") Action> actions
    ) {
        // 每个属性 try 用全新支持实例，避免执行器失败计数跨 try 残留
        TenantContextHolder.set(new TenantContext("t1", UUID.randomUUID().toString()));
        SoarStore store = new InMemorySoarStore();
        InMemoryActionExecutor executor = new InMemoryActionExecutor();
        SoarProperties props = new SoarProperties(3, 0, 10);
        WorkflowEngine engine = new InMemoryWorkflowEngine(store, executor, props);
        SoarService service = new SoarService(store, engine, executor, new InMemoryIdempotencyStore(),
                new TenantGuard(new InMemorySecurityAuditAlerter()));

        actions.forEach(store::putAction);
        List<Playbook.PlaybookStep> steps = IntStream.range(0, actions.size())
                .mapToObj(i -> new Playbook.PlaybookStep(actions.get(i).actionId(), Map.of()))
                .toList();
        store.putPlaybook(new Playbook("pb1", "t1", "pb1", steps));

        TriggerResult result = service.triggerPlaybook(
                new TriggerPlaybookRequest("pb1", Map.of("incidentId", "inc1")));

        // Property 6：最终状态必为终态
        assertThat(result.status().isTerminal()).isTrue();
        assertThat(result.status()).isIn(JobStatus.COMPLETED, JobStatus.FAILED, JobStatus.COMPENSATED);

        TenantContextHolder.clear();
    }
}
