package com.dlp.platform.soar.domain;

import java.util.List;
import java.util.Map;

/** SOAR playbook 剧本（Req 8.1）。 */
public record Playbook(String playbookId, String tenantId, String name, List<PlaybookStep> steps) {

    public Playbook {
        steps = steps == null ? List.of() : List.copyOf(steps);
    }

    public record PlaybookStep(String actionId, Map<String, Object> params) {
        public PlaybookStep {
            params = params == null ? Map.of() : Map.copyOf(params);
        }
    }
}
