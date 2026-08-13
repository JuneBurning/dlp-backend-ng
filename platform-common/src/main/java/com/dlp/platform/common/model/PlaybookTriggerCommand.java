package com.dlp.platform.common.model;

/** 告警触发的 playbook 命令（Task 24.2：告警→SOAR 自动触发）。 */
public record PlaybookTriggerCommand(
        String playbookId,
        String tenantId,
        String incidentId,
        String alertId,
        String ruleId
) {
}
