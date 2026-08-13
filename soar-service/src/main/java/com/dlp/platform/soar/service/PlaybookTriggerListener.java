package com.dlp.platform.soar.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.model.PlaybookTriggerCommand;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.Topics;
import com.dlp.platform.soar.api.TriggerPlaybookRequest;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * playbook 触发监听器（Task 24.2）。订阅 playbook-triggers，自动触发 SOAR playbook。
 */
@Component
public class PlaybookTriggerListener {

    private static final Logger log = LoggerFactory.getLogger(PlaybookTriggerListener.class);

    private final EventBus eventBus;
    private final SoarService soarService;

    public PlaybookTriggerListener(EventBus eventBus, SoarService soarService) {
        this.eventBus = eventBus;
        this.soarService = soarService;
    }

    @PostConstruct
    public void subscribe() {
        eventBus.subscribe(Topics.PLAYBOOK_TRIGGERS, this::onMessage);
    }

    private void onMessage(EventBusMessage message) {
        if (!(message.payload() instanceof PlaybookTriggerCommand cmd)) {
            return;
        }
        TenantContextHolder.set(new TenantContext(cmd.tenantId(), UUID.randomUUID().toString()));
        try {
            var result = soarService.triggerPlaybook(
                    new TriggerPlaybookRequest(cmd.playbookId(), Map.of("incidentId", cmd.incidentId())));
            log.info("告警自动触发 playbook 完成 tenantId={} playbookId={} jobId={} status={}",
                    cmd.tenantId(), cmd.playbookId(), result.jobId(), result.status());
        } catch (Exception e) {
            log.warn("告警触发 playbook 失败 tenantId={} playbookId={}: {}",
                    cmd.tenantId(), cmd.playbookId(), e.getMessage());
        } finally {
            TenantContextHolder.clear();
        }
    }
}
