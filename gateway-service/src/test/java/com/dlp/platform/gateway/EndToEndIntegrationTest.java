package com.dlp.platform.gateway;

import com.dlp.platform.audit.api.AuditQueryRequest;
import com.dlp.platform.audit.config.AuditProperties;
import com.dlp.platform.audit.service.AuditService;
import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.enums.Channel;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.TelemetryEvent;
import com.dlp.platform.common.storage.InMemoryAlertStore;
import com.dlp.platform.common.storage.InMemoryDlqStore;
import com.dlp.platform.common.storage.InMemoryEventBus;
import com.dlp.platform.common.storage.InMemoryEventStore;
import com.dlp.platform.common.storage.InMemoryObjectStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.ingest.api.IngestBatchRequest;
import com.dlp.platform.ingest.config.IngestProperties;
import com.dlp.platform.ingest.domain.AgentInfo;
import com.dlp.platform.ingest.domain.AgentToken;
import com.dlp.platform.ingest.ratelimit.RateLimitResult;
import com.dlp.platform.ingest.ratelimit.RateLimiter;
import com.dlp.platform.ingest.registry.InMemoryAgentRegistry;
import com.dlp.platform.ingest.service.IngestService;
import com.dlp.platform.stream.config.StreamProperties;
import com.dlp.platform.stream.detection.AlertPlaybookTrigger;
import com.dlp.platform.stream.detection.PlaybookMappingStore;
import com.dlp.platform.stream.persistence.RawEventConsumer;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 端到端集成测试（Task 24.3）。
 *
 * <p>检测（CEP + Aviator 规则引擎 + UEBA 基线）已迁移至 flink-jobs（Flink session 集群），
 * 本测试验证合并运行时下剩余链路：采集(Ingest) → 事件总线 → at-least-once 持久化 → 存储 → 查询(Audit)，
 * 以及告警→SOAR playbook 触发（告警由 flink-jobs 产出，此处直接往 alert-events 发 {@link Alert} 模拟）。
 * 多租户隔离贯穿采集/存储/查询全链路（Req 1.1/13.1/14.1）。
 */
class EndToEndIntegrationTest {

    private InMemoryEventBus eventBus;
    private InMemoryEventStore eventStore;
    private InMemoryObjectStore objectStore;
    private TenantGuard guard;
    private IngestService ingestService;
    private AuditService auditService;
    private com.dlp.platform.soar.repository.SoarStore soarStore;
    private com.dlp.platform.soar.service.SoarService soarService;
    private PlaybookMappingStore playbookMapping;

    @BeforeEach
    void setup() {
        eventBus = new InMemoryEventBus();
        InMemoryAlertStore alertStore = new InMemoryAlertStore();
        objectStore = new InMemoryObjectStore();
        InMemorySecurityAuditAlerter alerter = new InMemorySecurityAuditAlerter();
        guard = new TenantGuard(alerter);
        ObjectMapper objectMapper = new ObjectMapper();

        // 摄取层
        IngestProperties ingestProps = new IngestProperties(10000, 10_485_760, 100, 20, 86400);
        InMemoryAgentRegistry registry = new InMemoryAgentRegistry(ingestProps);
        RateLimiter rateLimiter = key -> RateLimitResult.permitted();
        ingestService = new IngestService(registry, rateLimiter, eventBus, objectMapper, guard, ingestProps);

        // 流处理配套层：at-least-once 持久化 + 告警→SOAR 触发（检测由 flink-jobs 承担）
        playbookMapping = new PlaybookMappingStore();
        AlertPlaybookTrigger alertTrigger = new AlertPlaybookTrigger(eventBus, playbookMapping);
        alertTrigger.subscribe();
        StreamProperties streamProps = new StreamProperties(0, 10, 5, 5000);
        RawEventConsumer consumer = new RawEventConsumer(eventBus, eventStore = new InMemoryEventStore(),
                new InMemoryDlqStore(), streamProps);
        consumer.subscribeToRawEvents();

        // SOAR 层
        soarStore = new com.dlp.platform.soar.repository.InMemorySoarStore();
        com.dlp.platform.soar.service.InMemoryActionExecutor actionExecutor =
                new com.dlp.platform.soar.service.InMemoryActionExecutor();
        com.dlp.platform.soar.config.SoarProperties soarProps = new com.dlp.platform.soar.config.SoarProperties(3, 0, 10);
        com.dlp.platform.soar.service.WorkflowEngine engine =
                new com.dlp.platform.soar.service.InMemoryWorkflowEngine(soarStore, actionExecutor, soarProps);
        soarService = new com.dlp.platform.soar.service.SoarService(soarStore, engine, actionExecutor,
                new com.dlp.platform.soar.repository.InMemoryIdempotencyStore(), guard);
        com.dlp.platform.soar.service.PlaybookTriggerListener triggerListener =
                new com.dlp.platform.soar.service.PlaybookTriggerListener(eventBus, soarService);
        triggerListener.subscribe();

        // 查询层
        auditService = new AuditService(eventStore, objectStore, guard, new AuditProperties(100000),
                new com.dlp.platform.audit.repository.InMemoryExportJobStore());

        TenantContextHolder.set(new TenantContext("t1", UUID.randomUUID().toString()));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private AgentToken registerAgent(String tenantId, String agentId) {
        TenantContextHolder.set(new TenantContext(tenantId, UUID.randomUUID().toString()));
        return ingestService.registerAgent(new AgentInfo(agentId, "host-1", "linux", "1.0.0"));
    }

    private void ingest(String tenantId, AgentToken token, Channel channel, Map<String, Object> event) {
        TenantContextHolder.set(new TenantContext(tenantId, UUID.randomUUID().toString()));
        ingestService.ingestBatch(token.token(), new IngestBatchRequest(channel.getCode(), List.of(event)));
    }

    /** 模拟 flink-jobs 产出的告警，直接发到 alert-events。 */
    private void emitAlert(String tenantId, String ruleId, String eventId) {
        Alert alert = new Alert("alert-" + eventId, tenantId, ruleId, AlertSeverity.HIGH, 70,
                List.of(eventId), AlertStatus.NEW, "network");
        eventBus.publish(Topics.ALERT_EVENTS, tenantId, tenantId, alert);
    }

    @Test
    void ingestToPersistenceToQuery_fullPipeline() {
        AgentToken token = registerAgent("t1", "a1");
        ingest("t1", token, Channel.FILE, Map.of("eventId", "e1", "filePath", "/secret.doc"));

        // 持久化路径：事件落地到存储（at-least-once，Req 14.1）
        assertThat(eventStore.count("t1")).isEqualTo(1);
        // 查询路径：审计查询命中已落地事件（Req 3.1）
        TenantContextHolder.set(new TenantContext("t1", UUID.randomUUID().toString()));
        Page<TelemetryEvent> page = auditService.query(new AuditQueryRequest("file", null, null, "secret", 1, 20));
        assertThat(page.getTotalCount()).isEqualTo(1);
    }

    @Test
    void multiTenantIsolation_acrossPipeline() {
        AgentToken t1Token = registerAgent("t1", "a1");
        AgentToken t2Token = registerAgent("t2", "a2");
        ingest("t1", t1Token, Channel.FILE, Map.of("eventId", "e-t1", "filePath", "/secret.doc"));
        ingest("t2", t2Token, Channel.FILE, Map.of("eventId", "e-t2", "filePath", "/secret.doc"));

        // 各租户仅见自身数据
        assertThat(eventStore.count("t1")).isEqualTo(1);
        assertThat(eventStore.count("t2")).isEqualTo(1);

        // t1 上下文查询 t2 的具体事件 → 命中不到（隔离）
        TenantContextHolder.set(new TenantContext("t1", UUID.randomUUID().toString()));
        assertThat(eventStore.findById("t1", "e-t2")).isEmpty();
        assertThat(auditService.query(new AuditQueryRequest("file", null, null, null, 1, 20)).getTotalCount())
                .isEqualTo(1); // 仅 t1 自己的 1 条
    }

    @Test
    void rawEventPersistedAtLeastOnce_replayLandsBoth() {
        AgentToken token = registerAgent("t1", "a1");
        // 同一 eventId 摄取两次 → 持久化路径不幂等（at-least-once），事件均落地
        ingest("t1", token, Channel.FILE, Map.of("eventId", "e1", "filePath", "/secret.doc"));
        ingest("t1", token, Channel.FILE, Map.of("eventId", "e1", "filePath", "/secret.doc"));
        assertThat(eventStore.count("t1")).isEqualTo(2);
    }

    @Test
    void alertTriggersSoarPlaybook() {
        // 注册 SOAR 资源（t1）：动作 + playbook
        soarStore.putAction(new com.dlp.platform.soar.domain.Action("act1", "t1", "act1", List.of(), 0, false));
        soarStore.putPlaybook(new com.dlp.platform.soar.domain.Playbook("PB1", "t1", "PB1",
                List.of(new com.dlp.platform.soar.domain.Playbook.PlaybookStep("act1", Map.of()))));
        // 策略 ruleId → 映射到 playbook PB1（Task 24.2 告警→SOAR 接线）
        playbookMapping.register("netsec.bruteforce", "PB1");

        AgentToken token = registerAgent("t1", "a1");
        ingest("t1", token, Channel.FILE, Map.of("eventId", "e1", "filePath", "/secret.doc"));
        // 模拟 flink-jobs 对该事件产出告警（ruleId=netsec.bruteforce）
        emitAlert("t1", "netsec.bruteforce", "e1");

        // 告警自动触发 playbook → run 创建并完成（Req 8.1）
        var jobs = soarStore.jobsByTenant("t1");
        assertThat(jobs).hasSize(1);
        assertThat(jobs.get(0).status()).isEqualTo(com.dlp.platform.common.enums.JobStatus.COMPLETED);
    }
}
