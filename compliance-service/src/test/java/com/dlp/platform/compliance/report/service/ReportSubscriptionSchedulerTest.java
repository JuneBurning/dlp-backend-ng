package com.dlp.platform.compliance.report.service;

import com.dlp.platform.compliance.report.repository.ReportSubscriptionEntity;
import com.dlp.platform.compliance.report.repository.ReportSubscriptionJpaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 报表订阅调度器单元测试（mock ReportSubscriptionJpaRepository + ReportService）。
 * 覆盖无订阅跳过、未到期跳过、到期触发 generate+save+nextSendAt 推进、generate 异常被吞。
 */
@ExtendWith(MockitoExtension.class)
class ReportSubscriptionSchedulerTest {

    @Mock ReportSubscriptionJpaRepository subscriptions;
    @Mock ReportService reportService;

    private ReportSubscriptionScheduler scheduler() {
        return new ReportSubscriptionScheduler(subscriptions, reportService);
    }

    private ReportSubscriptionEntity sub(String id, String cron, Instant nextSendAt) {
        ReportSubscriptionEntity s = new ReportSubscriptionEntity();
        s.setId(id);
        s.setTenantId("t-default");
        s.setTemplateId("tpl-1");
        s.setFormat("pdf");
        s.setCron(cron);
        s.setEnabled(true);
        s.setNextSendAt(nextSendAt);
        return s;
    }

    @Test
    void noSubscriptions_noop() {
        when(subscriptions.findByEnabledTrue()).thenReturn(List.of());
        scheduler().scanDueSubscriptions();
        verify(reportService, never()).generate(any());
    }

    @Test
    void subscriptionNotDue_skipped() {
        ReportSubscriptionEntity s = sub("sub-1", "0 0/5 * * * *", Instant.now().plusSeconds(3600));
        when(subscriptions.findByEnabledTrue()).thenReturn(List.of(s));
        scheduler().scanDueSubscriptions();
        verify(reportService, never()).generate(any());
        verify(subscriptions, never()).save(any());
    }

    @Test
    void subscriptionDueWithNullNextSendAt_triggersGenerateAndAdvancesSchedule() {
        ReportSubscriptionEntity s = sub("sub-1", "0 0/5 * * * *", null);
        when(subscriptions.findByEnabledTrue()).thenReturn(List.of(s));
        when(reportService.generate(any())).thenReturn("rj-1");

        scheduler().scanDueSubscriptions();

        verify(reportService).generate(any());
        ArgumentCaptor<ReportSubscriptionEntity> captor = ArgumentCaptor.forClass(ReportSubscriptionEntity.class);
        verify(subscriptions).save(captor.capture());
        ReportSubscriptionEntity saved = captor.getValue();
        assertThat(saved.getLastSentAt()).isNotNull();
        // next_send_at 被推进到未来
        assertThat(saved.getNextSendAt()).isAfter(Instant.now());
    }

    @Test
    void subscriptionDueWithPastNextSendAt_triggers() {
        ReportSubscriptionEntity s = sub("sub-2", "0 0/30 * * * *", Instant.now().minusSeconds(60));
        when(subscriptions.findByEnabledTrue()).thenReturn(List.of(s));
        when(reportService.generate(any())).thenReturn("rj-2");

        scheduler().scanDueSubscriptions();
        verify(reportService).generate(any());
        verify(subscriptions).save(any());
    }

    @Test
    void generateThrows_exceptionSwallowedNoSave() {
        ReportSubscriptionEntity s = sub("sub-3", "0 0/5 * * * *", null);
        when(subscriptions.findByEnabledTrue()).thenReturn(List.of(s));
        when(reportService.generate(any())).thenThrow(new RuntimeException("template missing"));

        scheduler().scanDueSubscriptions(); // 不向上抛
        verify(reportService).generate(any());
        verify(subscriptions, never()).save(any());
    }

    @Test
    void mixedDueAndNotDue_onlyDueTriggered() {
        ReportSubscriptionEntity due = sub("due", "0 0/5 * * * *", null);
        ReportSubscriptionEntity notDue = sub("notdue", "0 0/5 * * * *", Instant.now().plusSeconds(7200));
        when(subscriptions.findByEnabledTrue()).thenReturn(List.of(due, notDue));
        when(reportService.generate(any())).thenReturn("rj-x");

        scheduler().scanDueSubscriptions();
        verify(reportService, times(1)).generate(any());
        verify(subscriptions, times(1)).save(any());
    }
}
