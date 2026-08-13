package com.dlp.platform.investigation.api;

/** 证据存入结果（Req 15.1）。 */
public record StoreEvidenceResponse(String evidenceId, String objectRef, String hash) {
}
