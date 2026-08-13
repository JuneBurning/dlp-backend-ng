package com.dlp.platform.dlp.api;

import java.time.Instant;
import java.util.List;

/** 单事件处置结果（Req 4.4）。 */
public record HandleResult(String eventId, String status, String operator, Instant timestamp) {

    public HandleResult {
        if (timestamp == null) {
            timestamp = Instant.now();
        }
    }
}
