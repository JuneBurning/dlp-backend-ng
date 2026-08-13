package com.dlp.platform.soar.domain;

import java.util.List;

/**
 * SOAR 动作（Req 8.3/8.4）。
 * failFirstN：前 N 次执行失败（用于测试重试）；permanentFail：永久失败（用于测试补偿）。
 */
public record Action(
        String actionId, String tenantId, String name,
        List<String> requiredParams, int failFirstN, boolean permanentFail
) {
    public Action {
        requiredParams = requiredParams == null ? List.of() : List.copyOf(requiredParams);
    }
}
