package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * 证据中心 DTO（对接 apps/web-antd/src/api/dlp/evidence-center.ts）。
 * 证据元数据 = JPA（PostgreSQL），证据对象本体预留 ObjectStore(MinIO) 的 object_key。
 */
public final class EvidenceCenterApi {

    private EvidenceCenterApi() {
    }

    public record EvidenceCenterItem(
            String id, String title, String type, String source, String severity,
            String preservationStatus, String hash, String size, String owner,
            String summary, List<String> tags, String linkedAsset, String linkedEventId,
            String linkedIncidentId, String retention, String collectedAt
    ) {
    }

    public record ChainOfCustodyEntry(String action, String actor, String time) {
    }

    public record LinkedObject(String label, String value, String route) {
    }

    public record EvidencePreview(List<String> highlights, List<String> lines) {
    }

    public record EvidenceCenterDetail(
            String id, String title, String type, String source, String severity,
            String preservationStatus, String hash, String size, String owner,
            String summary, List<String> tags, String linkedAsset, String linkedEventId,
            String linkedIncidentId, String retention, String collectedAt,
            List<ChainOfCustodyEntry> chainOfCustody, List<String> controlPoints,
            EvidencePreview preview, List<LinkedObject> linkedObjects
    ) {
    }

    public record EvidenceCenterStats(
            long total, long preserved, long archived, long exported, long critical
    ) {
    }

    public record EvidenceCenterListResponse(
            List<EvidenceCenterItem> items, long total, int page, int pageSize, EvidenceCenterStats stats
    ) {
    }

    public record EvidenceCenterBatchPayload(
            String action, List<String> ids, String incidentId
    ) {
    }

    public record EvidenceCenterBatchResult(boolean success, int count) {
    }
}
