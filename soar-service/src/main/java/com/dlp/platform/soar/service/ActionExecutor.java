package com.dlp.platform.soar.service;

import com.dlp.platform.soar.domain.Action;

import java.util.Map;

/**
 * 动作执行器（第三方集成调用抽象，Req 8.3）。
 * 抽象接缝：内存实现模拟成功/失败以驱动重试与补偿路径；真实实现对接集成 API。
 */
public interface ActionExecutor {

    /**
     * 执行动作。失败时抛 ActionFailedException。
     *
     * @param attempt 当前尝试序号（1 起），供幂等/状态化实现使用
     */
    void execute(Action action, Map<String, Object> params, int attempt);

    /**
     * 补偿（saga 逆序回滚）一个已成功执行的动作。失败时抛 ActionFailedException（Req 8.10）。
     */
    void compensate(Action action, Map<String, Object> params, int attempt);

    /** 重置某动作的失败计数（供测试隔离）。 */
    void reset(String actionId);
}
