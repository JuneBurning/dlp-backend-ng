package com.dlp.platform.dlp.api;

import java.util.List;

/** 批量处置结果（Req 4.6）：成功/失败计数与每个失败事件的原因。 */
public record BatchResult(int successCount, int failureCount, List<BatchFailure> failures) {

    public BatchResult {
        failures = failures == null ? List.of() : List.copyOf(failures);
    }

    public record BatchFailure(String eventId, String reason) {
    }
}
