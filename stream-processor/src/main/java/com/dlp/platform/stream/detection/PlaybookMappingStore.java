package com.dlp.platform.stream.detection;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 告警规则→playbook 映射（Task 24.2）。由管理端/配置注册；AlertPlaybookTrigger 查询。
 */
@Component
public class PlaybookMappingStore {

    private final Map<String, String> byRuleId = new ConcurrentHashMap<>();

    public void register(String ruleId, String playbookId) {
        byRuleId.put(ruleId, playbookId);
    }

    public Optional<String> lookup(String ruleId) {
        return Optional.ofNullable(byRuleId.get(ruleId));
    }

    public void clear() {
        byRuleId.clear();
    }
}
