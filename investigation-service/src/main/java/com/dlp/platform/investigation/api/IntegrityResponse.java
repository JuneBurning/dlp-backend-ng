package com.dlp.platform.investigation.api;

/** 证据完整性校验结果（Req 15.2/15.3）。 */
public record IntegrityResponse(String evidenceId, boolean intact, String registeredHash, String recomputedHash) {
}
