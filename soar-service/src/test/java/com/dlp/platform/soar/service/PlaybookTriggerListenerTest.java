package com.dlp.platform.soar.service;

import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.model.PlaybookTriggerCommand;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.common.enums.JobStatus;
import com.dlp.platform.soar.api.TriggerPlaybookRequest;
import com.dlp.platform.soar.api.TriggerResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * playbook 触发监听器单元测试（Mockito）。验证 subscribe 注册到正确 topic，
 * 收到 PlaybookTriggerCommand 时调 SoarService.triggerPlaybook（含 incidentId 参数），
 * 非 PlaybookTriggerCommand 载荷忽略，异常被吞（不向上抛），TenantContext 设置与清理。
 */
@ExtendWith(MockitoExtension.class)
class PlaybookTriggerListenerTest {

    @Mock EventBus eventBus;
    @Mock SoarService soarService;

    private PlaybookTriggerListener listener;

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    private PlaybookTriggerListener listener() {
        listener = new PlaybookTriggerListener(eventBus, soarService);
        return listener;
    }

    @Test
    void subscribe_registersOnPlaybookTriggersTopic() {
        listener().subscribe();
        verify(eventBus).subscribe(eq(Topics.PLAYBOOK_TRIGGERS), any());
    }

    @Test
    void onMessage_validCommand_triggersPlaybookWithIncidentId() {
        listener().subscribe();
        Consumer<EventBusMessage> consumer = captureConsumer();

        when(soarService.triggerPlaybook(any(TriggerPlaybookRequest.class)))
                .thenReturn(new TriggerResult("job-1", JobStatus.PENDING));

        consumer.accept(message(new PlaybookTriggerCommand("pb-1", "t-acme", "inc-9", "al-1", "rl-1")));

        ArgumentCaptor<TriggerPlaybookRequest> reqCaptor = ArgumentCaptor.forClass(TriggerPlaybookRequest.class);
        verify(soarService).triggerPlaybook(reqCaptor.capture());
        assertThat(reqCaptor.getValue().playbookId()).isEqualTo("pb-1");
        assertThat(reqCaptor.getValue().incidentCtx()).containsEntry("incidentId", "inc-9");
    }

    @Test
    void onMessage_wrongPayloadType_ignored() {
        listener().subscribe();
        Consumer<EventBusMessage> consumer = captureConsumer();
        consumer.accept(message("not-a-command"));
        verifyNoInteractions(soarService);
    }

    @Test
    void onMessage_soarThrows_exceptionSwallowed() {
        listener().subscribe();
        Consumer<EventBusMessage> consumer = captureConsumer();
        when(soarService.triggerPlaybook(any())).thenThrow(new RuntimeException("boom"));

        // 不应向上抛
        consumer.accept(message(new PlaybookTriggerCommand("pb-x", "t", "inc", "al", "rl")));
        verify(soarService).triggerPlaybook(any());
    }

    @Test
    void onMessage_clearsTenantContextAfterwards() {
        listener().subscribe();
        Consumer<EventBusMessage> consumer = captureConsumer();
        when(soarService.triggerPlaybook(any())).thenReturn(new TriggerResult("j", JobStatus.PENDING));

        consumer.accept(message(new PlaybookTriggerCommand("pb", "t-acme", "inc", "al", "rl")));
        // 处理后 ThreadLocal 应被清理
        assertThat(TenantContextHolder.get()).isNull();
    }

    @Test
    void onMessage_soarThrows_stillClearsTenantContext() {
        listener().subscribe();
        Consumer<EventBusMessage> consumer = captureConsumer();
        when(soarService.triggerPlaybook(any())).thenThrow(new RuntimeException("boom"));

        consumer.accept(message(new PlaybookTriggerCommand("pb", "t-acme", "inc", "al", "rl")));
        assertThat(TenantContextHolder.get()).isNull();
    }

    @SuppressWarnings("unchecked")
    private Consumer<EventBusMessage> captureConsumer() {
        ArgumentCaptor<Consumer<EventBusMessage>> captor = ArgumentCaptor.forClass(Consumer.class);
        verify(eventBus).subscribe(eq(Topics.PLAYBOOK_TRIGGERS), captor.capture());
        return captor.getValue();
    }

    private EventBusMessage message(Object payload) {
        return new EventBusMessage(Topics.PLAYBOOK_TRIGGERS, "t-acme", "inc-9", payload, Instant.now(), 0L);
    }
}
