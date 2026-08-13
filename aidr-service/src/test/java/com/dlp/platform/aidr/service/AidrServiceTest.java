package com.dlp.platform.aidr.service;

import com.dlp.platform.common.api.Page;
import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.storage.InMemoryVectorStore;
import com.dlp.platform.common.storage.VectorHit;
import com.dlp.platform.common.tenant.InMemorySecurityAuditAlerter;
import com.dlp.platform.common.tenant.InMemoryTenantRegistry;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.aidr.api.AccessLogQueryRequest;
import com.dlp.platform.aidr.api.SemanticSearchRequest;
import com.dlp.platform.aidr.config.AidrProperties;
import com.dlp.platform.aidr.domain.AccessLog;
import com.dlp.platform.aidr.domain.AiApp;
import com.dlp.platform.aidr.repository.AidrStore;
import com.dlp.platform.aidr.repository.InMemoryAidrStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AIDR 服务单元测试（Req 10.1–10.6 的边界与错误分支）。
 */
class AidrServiceTest {

    private static final String TENANT = "t1";

    private AidrStore store;
    private InMemoryVectorStore vectorStore;
    private InMemoryTenantRegistry tenantRegistry;
    private AidrService service;

    @BeforeEach
    void setup() {
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        store = new InMemoryAidrStore();
        vectorStore = new InMemoryVectorStore();
        tenantRegistry = new InMemoryTenantRegistry();
        tenantRegistry.register(TENANT); // t1 为已存在租户
        service = new AidrService(store, vectorStore, new TenantGuard(new InMemorySecurityAuditAlerter()),
                new AidrProperties(100, 100, 8), tenantRegistry, new com.dlp.platform.aidr.embedding.HashingEmbeddingService(8));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @Test
    void listAiApps_empty_returnsEmptyList() {
        assertThat(service.listAiApps()).isEmpty();
    }

    @Test
    void listAiApps_tenantNotExist_rejected() {
        // 切到未注册租户 t2 → 拒绝（Req 10.2）
        TenantContextHolder.set(new TenantContext("t2", UUID.randomUUID().toString()));
        assertThatThrownBy(() -> service.listAiApps())
                .isInstanceOf(com.dlp.platform.common.exception.BusinessRuleException.class);
    }

    @Test
    void listAiApps_happy() {
        store.putApp(new AiApp("app1", TENANT, "ChatGPT", "chat"));
        assertThat(service.listAiApps()).hasSize(1);
    }

    @Test
    void queryAccessLogs_invalidPagination_rejected() {
        assertThatThrownBy(() -> service.queryAccessLogs(new AccessLogQueryRequest(null, null, null, 0, 20)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.queryAccessLogs(new AccessLogQueryRequest(null, null, null, 1, 101)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void queryAccessLogs_empty_totalZero() {
        Page<AccessLog> page = service.queryAccessLogs(new AccessLogQueryRequest(null, null, null, 1, 20));
        assertThat(page.getData()).isEmpty();
        assertThat(page.getTotalCount()).isZero();
    }

    @Test
    void queryAccessLogs_happy() {
        store.putLog(new AccessLog("l1", TENANT, "app1", Instant.now(), java.util.Map.of()));
        store.putLog(new AccessLog("l2", TENANT, "app1", Instant.now(), java.util.Map.of()));
        Page<AccessLog> page = service.queryAccessLogs(new AccessLogQueryRequest("app1", null, null, 1, 20));
        assertThat(page.getTotalCount()).isEqualTo(2);
    }

    @Test
    void semanticSearch_topKOutOfRange_rejected() {
        assertThatThrownBy(() -> service.semanticSearch(new SemanticSearchRequest("prompt", 0)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> service.semanticSearch(new SemanticSearchRequest("prompt", 101)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void semanticSearch_blankPrompt_rejected() {
        assertThatThrownBy(() -> service.semanticSearch(new SemanticSearchRequest("  ", 5)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void semanticSearch_happy_returnsSortedHits() {
        // 写入若干向量
        vectorStore.upsert(TENANT, "doc1", service.embed("secret data"), java.util.Map.of("title", "a"));
        vectorStore.upsert(TENANT, "doc2", service.embed("secret data"), java.util.Map.of("title", "b"));
        List<VectorHit> hits = service.semanticSearch(new SemanticSearchRequest("secret", 10));
        assertThat(hits).hasSize(2);
        // 相似度降序
        assertThat(hits.get(0).similarity()).isGreaterThanOrEqualTo(hits.get(1).similarity());
    }

    @Test
    void semanticSearch_empty_returnsEmptyList() {
        List<VectorHit> hits = service.semanticSearch(new SemanticSearchRequest("anything", 5));
        assertThat(hits).isEmpty();
    }

    @Test
    void ingestAccessLog_persistsAndReturnsLogId() {
        String logId = service.ingestAccessLog(new com.dlp.platform.aidr.api.AccessLogIngestRequest(
                "app1", "u1", "Prompt 注入", "critical", true, true, java.util.Map.of("ip", "1.2.3.4")));
        assertThat(logId).startsWith("al-");
        // 日志已落库（findLogs 返回）
        Page<AccessLog> page = service.queryAccessLogs(new AccessLogQueryRequest(null, null, null, 1, 20));
        assertThat(page.getData()).hasSize(1);
        AccessLog log = page.getData().get(0);
        assertThat(log.appId()).isEqualTo("app1");
        assertThat(log.fields()).containsEntry("user", "u1").containsEntry("blocked", true);
    }

    @Test
    void ingestAccessLog_missingAppId_rejected() {
        assertThatThrownBy(() -> service.ingestAccessLog(new com.dlp.platform.aidr.api.AccessLogIngestRequest(
                null, "u1", "x", "low", false, false, null)))
                .isInstanceOf(ValidationException.class);
    }
}
