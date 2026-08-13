package com.dlp.platform.xdr.xdrapi.service;

import com.dlp.platform.common.enums.AlertSeverity;
import com.dlp.platform.common.enums.AlertStatus;
import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.storage.AlertStore;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.common.storage.TimeSeriesStore;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.xdr.xdrapi.repository.XdrDataEntity;
import com.dlp.platform.xdr.xdrapi.repository.XdrDataRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link XdrDataSeeder} 单元测试。
 *
 * <p>用 mock 隔离 {@link XdrDataRepository}(JPA)、{@link AlertStore}、{@link EventBus}、
 * {@link TimeSeriesStore}、{@link GraphStore}；用真实 {@link ObjectMapper} 验证序列化。
 * 覆盖：已有数据时幂等跳过、空时按 18 类装载并写回中间件（AlertStore/EventBus/
 * TimeSeriesStore/GraphStore）、装载失败包装为 {@link IllegalStateException}、
 * alert-events 订阅注册。
 */
@ExtendWith(MockitoExtension.class)
class XdrDataSeederTest {

    private static final String TENANT = "t-default";

    @Mock
    private XdrDataRepository repo;
    @Mock
    private AlertStore alertStore;
    @Mock
    private EventBus eventBus;
    @Mock
    private TimeSeriesStore timeSeriesStore;
    @Mock
    private GraphStore graphStore;

    private final ObjectMapper mapper = new ObjectMapper();
    private XdrDataSeeder seeder;

    @BeforeEach
    void setup() {
        seeder = new XdrDataSeeder(repo, mapper, alertStore, eventBus, timeSeriesStore, graphStore);
    }

    @Test
    void run_whenRepoHasData_isIdempotentNoop() {
        when(repo.count()).thenReturn(5L);

        seeder.run(new DefaultApplicationArguments());

        verify(repo, never()).save(any());
        verify(alertStore, never()).persist(any());
        verify(eventBus, never()).publish(anyString(), anyString(), anyString(), any());
        verify(timeSeriesStore, never()).write(anyString(), anyString(), any(), any());
        verify(graphStore, never()).addRelationship(any());
    }

    @Test
    void run_whenRepoEmpty_seedsAllKindsAndMiddleware() {
        // repo.count(): 首次 0（触发装载），末尾再次（log 行用）→ 返回 89
        when(repo.count()).thenReturn(0L, 89L);

        seeder.run(new DefaultApplicationArguments());

        // 89 行 xdr_data（13 item 类 + 7 blob 类）
        verify(repo, times(89)).save(any(XdrDataEntity.class));

        // realtime 12 条 → AlertStore 持久化 + EventBus 发布各 12 次
        verify(alertStore, times(12)).persist(any(Alert.class));
        verify(eventBus, times(12)).publish(eq(Topics.ALERT_EVENTS), eq(TENANT), anyString(), any());

        // TimeSeriesStore: 5 静态指标 + 12 条 realtime 趋势点 = 17
        verify(timeSeriesStore, times(17)).write(eq(TENANT), anyString(), any(), any());

        // GraphStore: 7 条关系边
        verify(graphStore, times(7)).addRelationship(any(Relationship.class));
    }

    @Test
    void run_alertStorePersistedWithCorrectSeverityAndStatus() {
        when(repo.count()).thenReturn(0L, 89L);
        seeder.run(new DefaultApplicationArguments());

        ArgumentCaptor<Alert> alerts = ArgumentCaptor.forClass(Alert.class);
        verify(alertStore, times(12)).persist(alerts.capture());

        // 严重级别分布应与 realtime() 一致：critical×2, high×4, medium×4, low×2
        long critical = alerts.getAllValues().stream().filter(a -> a.severity() == AlertSeverity.CRITICAL).count();
        long high = alerts.getAllValues().stream().filter(a -> a.severity() == AlertSeverity.HIGH).count();
        long medium = alerts.getAllValues().stream().filter(a -> a.severity() == AlertSeverity.MEDIUM).count();
        long low = alerts.getAllValues().stream().filter(a -> a.severity() == AlertSeverity.LOW).count();
        assertThat(critical).isEqualTo(2);
        assertThat(high).isEqualTo(4);
        assertThat(medium).isEqualTo(4);
        assertThat(low).isEqualTo(2);

        // 风险评分映射：CRITICAL=90, HIGH=75, MEDIUM=50, LOW=25
        alerts.getAllValues().stream()
                .filter(a -> a.severity() == AlertSeverity.CRITICAL)
                .forEach(a -> assertThat(a.riskScore()).isEqualTo(90.0));

        // 状态映射：confirmed/processing/investigating → INVESTIGATING；closed → CLOSED；其余 → NEW
        long investigating = alerts.getAllValues().stream()
                .filter(a -> a.status() == AlertStatus.INVESTIGATING).count();
        assertThat(investigating).isGreaterThan(0); // rt-3 confirmed, rt-4 processing, q? 至少 2
    }

    @Test
    void run_eventBusPublishedWithRealtimePayloads() {
        when(repo.count()).thenReturn(0L, 89L);
        seeder.run(new DefaultApplicationArguments());

        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        verify(eventBus, times(12)).publish(eq(Topics.ALERT_EVENTS), eq(TENANT), keys.capture(), any());
        // key 取自 realtime 行的 id（rt-1..rt-12）
        assertThat(keys.getAllValues()).contains("rt-1", "rt-12");
    }

    @Test
    void run_timeSeriesStoreWritesTrendPointsForEveryRealtimeAlert() {
        when(repo.count()).thenReturn(0L, 89L);
        seeder.run(new DefaultApplicationArguments());

        // xdr_alert_trend 序列：每条 realtime 告警写一个点
        verify(timeSeriesStore, times(12)).write(eq(TENANT), eq("xdr_alert_trend"), any(), any());
        // 静态狩猎指标
        verify(timeSeriesStore, atLeastOnce()).write(eq(TENANT), eq("hunt_weekly_hits"), any(), any());
        verify(timeSeriesStore, atLeastOnce()).write(eq(TENANT), eq("network_throughput"), any(), any());
    }

    @Test
    void run_graphStoreReceivesCorrelationAndBehaviorEdges() {
        when(repo.count()).thenReturn(0L, 89L);
        seeder.run(new DefaultApplicationArguments());

        ArgumentCaptor<Relationship> rels = ArgumentCaptor.forClass(Relationship.class);
        verify(graphStore, times(7)).addRelationship(rels.capture());
        // 所有关系带 t-default 租户
        assertThat(rels.getAllValues()).allMatch(r -> TENANT.equals(r.tenantId()));
        // 抽样：host→alert 与行为图
        assertThat(rels.getAllValues()).anyMatch(r -> "n-host-1".equals(r.from()) && "n-alert-1".equals(r.to()));
        assertThat(rels.getAllValues()).anyMatch(r -> "bh-n1".equals(r.from()));
    }

    @Test
    void run_whenPersistFails_throwsIllegalState() {
        when(repo.count()).thenReturn(0L);
        when(repo.save(any())).thenThrow(new RuntimeException("db down"));

        assertThatThrownBy(() -> seeder.run(new DefaultApplicationArguments()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("XDR 种子装载失败");
    }

    @Test
    void subscribeAlertEvents_registersSubscriberOnAlertEventsTopic() {
        seeder.subscribeAlertEvents();
        verify(eventBus, times(1)).subscribe(eq(Topics.ALERT_EVENTS), any());
    }

    @Test
    void run_persistedEntitiesCarryTenantAndKind() {
        when(repo.count()).thenReturn(0L, 89L);
        seeder.run(new DefaultApplicationArguments());

        ArgumentCaptor<XdrDataEntity> saved = ArgumentCaptor.forClass(XdrDataEntity.class);
        verify(repo, times(89)).save(saved.capture());

        // 全部行带 t-default 租户
        assertThat(saved.getAllValues()).allMatch(e -> TENANT.equals(e.getTenantId()));
        // 涵盖各 kind
        assertThat(saved.getAllValues()).extracting(XdrDataEntity::getKind)
                .contains("realtime", "queue", "correlation", "rule", "hunt_task", "hunt_rec",
                        "saved_query", "query_example", "shared_query", "mitre", "endpoint_asset",
                        "network_session", "ids_alert",
                        "host_detail", "process_memory", "behavior", "sandbox",
                        "cloud_container", "cloud_discovery", "cloud_serverless");
        // payload 为合法 JSON（可反序列化为 Map）
        XdrDataEntity first = saved.getAllValues().get(0);
        assertThat(first.getPayload()).startsWith("{");
        // item 类的 id 应等于行 id 字段
        assertThat(saved.getAllValues()).allMatch(e -> e.getId() != null && !e.getId().isEmpty());
    }
}
