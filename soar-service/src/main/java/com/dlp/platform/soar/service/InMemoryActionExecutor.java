package com.dlp.platform.soar.service;

import com.dlp.platform.soar.domain.Action;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 内存动作执行器。默认兜底实现。
 * 模拟失败：permanentFail 永久失败；failFirstN 前 N 次失败、之后成功（驱动重试/补偿路径）。
 * compensationFailingActions 标记补偿失败的动作（供测试补偿失败→最终 FAILED 路径）。
 */
@Component
public class InMemoryActionExecutor implements ActionExecutor {

    private final ConcurrentHashMap<String, AtomicInteger> attempts = new ConcurrentHashMap<>();
    private final Set<String> compensationFailingActions = ConcurrentHashMap.newKeySet();

    @Override
    public void execute(Action action, Map<String, Object> params, int attempt) {
        if (action.permanentFail()) {
            throw new ActionFailedException(action.actionId(), attempt, "permanent failure");
        }
        if (action.failFirstN() > 0) {
            int n = attempts.computeIfAbsent(action.actionId(), k -> new AtomicInteger()).incrementAndGet();
            if (n <= action.failFirstN()) {
                throw new ActionFailedException(action.actionId(), attempt, "simulated failure #" + n);
            }
        }
    }

    @Override
    public void compensate(Action action, Map<String, Object> params, int attempt) {
        if (compensationFailingActions.contains(action.actionId())) {
            throw new ActionFailedException(action.actionId(), attempt, "compensation failure");
        }
        // 默认补偿成功
    }

    /** 标记某动作的补偿会失败（供测试）。 */
    public void markCompensationFailing(String actionId) {
        compensationFailingActions.add(actionId);
    }

    @Override
    public void reset(String actionId) {
        attempts.remove(actionId);
        compensationFailingActions.remove(actionId);
    }

    public void clear() {
        attempts.clear();
        compensationFailingActions.clear();
    }
}
