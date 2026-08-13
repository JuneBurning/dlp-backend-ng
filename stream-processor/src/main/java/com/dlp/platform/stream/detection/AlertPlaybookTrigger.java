package com.dlp.platform.stream.detection;

import com.dlp.platform.common.model.Alert;
import com.dlp.platform.common.model.PlaybookTriggerCommand;
import com.dlp.platform.common.storage.EventBus;
import com.dlp.platform.common.storage.EventBusMessage;
import com.dlp.platform.common.storage.Topics;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 告警→SOAR 触发器（Task 24.2）。订阅 alert-events，按 ruleId 查 playbook 映射，
 * 命中则发布 playbook-triggers 命令供 SOAR 自动触发 playbook。
 */
@Component
public class AlertPlaybookTrigger {

    private static final Logger log = LoggerFactory.getLogger(AlertPlaybookTrigger.class);

    private final EventBus eventBus;
    private final PlaybookMappingStore mappingStore;

    public AlertPlaybookTrigger(EventBus eventBus, PlaybookMappingStore mappingStore) {
        this.eventBus = eventBus;
        this.mappingStore = mappingStore;
    }

    @PostConstruct
    public void subscribe() {
        eventBus.subscribe(Topics.ALERT_EVENTS, this::onMessage);
    }

    private void onMessage(EventBusMessage message) {
        if (!(message.payload() instanceof Alert alert)) {
            return;
        }
        mappingStore.lookup(alert.ruleId()).ifPresentOrElse(playbookId -> {
            String incidentId = "inc-" + alert.alertId();
            PlaybookTriggerCommand cmd = new PlaybookTriggerCommand(
                    playbookId, alert.tenantId(), incidentId, alert.alertId(), alert.ruleId());
            eventBus.publish(Topics.PLAYBOOK_TRIGGERS, alert.tenantId(), alert.tenantId(), cmd);
            log.info("告警触发 SOAR playbook tenantId={} alertId={} playbookId={}",
                    alert.tenantId(), alert.alertId(), playbookId);
        }, () -> log.debug("告警无 playbook 映射，跳过触发 alertId={} ruleId={}", alert.alertId(), alert.ruleId()));
    }
}
