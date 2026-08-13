package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.ChainOfCustodyEntry;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidenceCenterBatchPayload;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidenceCenterBatchResult;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidenceCenterDetail;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidenceCenterItem;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidenceCenterListResponse;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidenceCenterStats;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.EvidencePreview;
import com.dlp.platform.dlp.dlpapi.api.EvidenceCenterApi.LinkedObject;
import com.dlp.platform.dlp.dlpapi.repository.EvidenceEntity;
import com.dlp.platform.dlp.dlpapi.repository.EvidenceJpaRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * 证据中心服务（对接 /dlp/evidence-center/*）。
 * 证据元数据 = JPA（PostgreSQL）；证据对象本体预留 ObjectStore(MinIO) 的 object_key（本轮未落 MinIO）。
 */
@Service
public class EvidenceCenterService {

    private final EvidenceJpaRepository repo;
    private final TenantGuard guard;
    private final JsonSupport json;
    private final ObjectMapper mapper;

    public EvidenceCenterService(EvidenceJpaRepository repo, TenantGuard guard,
                                 JsonSupport json, ObjectMapper mapper) {
        this.repo = repo;
        this.guard = guard;
        this.json = json;
        this.mapper = mapper;
    }

    public EvidenceCenterListResponse list(String keyword, String type, String source,
                                           String severity, String preservationStatus,
                                           Integer page, Integer pageSize) {
        String tenantId = guard.currentTenantId();
        List<EvidenceEntity> filtered = repo.findByTenantId(tenantId).stream()
                .filter(e -> keyword == null || keyword.isBlank()
                        || contains(e.getTitle(), keyword) || contains(e.getOwner(), keyword)
                        || contains(e.getSummary(), keyword))
                .filter(e -> type == null || type.isBlank() || type.equalsIgnoreCase(e.getType()))
                .filter(e -> source == null || source.isBlank() || source.equalsIgnoreCase(e.getSource()))
                .filter(e -> severity == null || severity.isBlank() || severity.equalsIgnoreCase(e.getSeverity()))
                .filter(e -> preservationStatus == null || preservationStatus.isBlank()
                        || preservationStatus.equalsIgnoreCase(e.getPreservationStatus()))
                .sorted(Comparator.comparing(EvidenceEntity::getCollectedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<EvidenceCenterItem> items = filtered.stream().skip((long) (p - 1) * s).limit(s)
                .map(this::toItem).toList();
        EvidenceCenterStats stats = new EvidenceCenterStats(
                total,
                filtered.stream().filter(e -> "preserved".equalsIgnoreCase(e.getPreservationStatus())).count(),
                filtered.stream().filter(e -> "archived".equalsIgnoreCase(e.getPreservationStatus())).count(),
                filtered.stream().filter(e -> "exported".equalsIgnoreCase(e.getPreservationStatus())).count(),
                filtered.stream().filter(e -> "critical".equalsIgnoreCase(e.getSeverity())).count());
        return new EvidenceCenterListResponse(items, total, p, s, stats);
    }

    public EvidenceCenterDetail detail(String id) {
        EvidenceEntity e = requireOwned(id);
        List<ChainOfCustodyEntry> chain = parseList(e.getChainOfCustody(), ChainOfCustodyEntry.class);
        List<LinkedObject> linked = parseList(e.getLinkedObjects(), LinkedObject.class);
        List<String> controlPoints = json.parseStringList(e.getControlPoints());
        EvidencePreview preview = parsePreview(e.getPreview());
        return new EvidenceCenterDetail(e.getId(), e.getTitle(), e.getType(), e.getSource(),
                e.getSeverity(), e.getPreservationStatus(), e.getHash(), e.getSize(), e.getOwner(),
                e.getSummary(), json.parseStringList(e.getTags()), e.getLinkedAsset(),
                e.getLinkedEventId(), e.getLinkedIncidentId(), e.getRetention(),
                e.getCollectedAt() == null ? null : e.getCollectedAt().toString(),
                chain, controlPoints, preview, linked);
    }

    public EvidenceCenterBatchResult batch(EvidenceCenterBatchPayload payload) {
        if (payload == null || payload.ids() == null || payload.action() == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "ids/action 不能为空");
        }
        int count = 0;
        for (String id : payload.ids()) {
            try {
                EvidenceEntity e = requireOwned(id);
                switch (payload.action()) {
                    case "archive" -> e.setPreservationStatus("archived");
                    case "export" -> e.setPreservationStatus("exported");
                    case "preserve" -> e.setPreservationStatus("preserved");
                    case "link-incident" -> e.setLinkedIncidentId(payload.incidentId());
                    default -> {
                    }
                }
                repo.save(e);
                count++;
            } catch (Exception ex) {
                // 单条失败继续
            }
        }
        return new EvidenceCenterBatchResult(true, count);
    }

    // ---- helpers ----

    private EvidenceEntity requireOwned(String id) {
        EvidenceEntity e = repo.findById(id)
                .orElseThrow(() -> new NotFoundException("证据不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private EvidenceCenterItem toItem(EvidenceEntity e) {
        return new EvidenceCenterItem(e.getId(), e.getTitle(), e.getType(), e.getSource(),
                e.getSeverity(), e.getPreservationStatus(), e.getHash(), e.getSize(), e.getOwner(),
                e.getSummary(), json.parseStringList(e.getTags()), e.getLinkedAsset(),
                e.getLinkedEventId(), e.getLinkedIncidentId(), e.getRetention(),
                e.getCollectedAt() == null ? null : e.getCollectedAt().toString());
    }

    private EvidencePreview parsePreview(String jsonText) {
        if (jsonText == null || jsonText.isBlank()) return new EvidencePreview(List.of(), List.of());
        try {
            Map<String, Object> m = mapper.readValue(jsonText, new TypeReference<>() {
            });
            List<String> highlights = toStringList(m.get("highlights"));
            List<String> lines = toStringList(m.get("lines"));
            return new EvidencePreview(highlights, lines);
        } catch (Exception ex) {
            return new EvidencePreview(List.of(), List.of());
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> toStringList(Object o) {
        if (o instanceof List<?> l) {
            List<String> r = new ArrayList<>();
            for (Object x : l) r.add(x == null ? "" : String.valueOf(x));
            return r;
        }
        return List.of();
    }

    private <T> List<T> parseList(String jsonText, Class<T> type) {
        if (jsonText == null || jsonText.isBlank()) return List.of();
        try {
            return mapper.readValue(jsonText, mapper.getTypeFactory().constructCollectionType(List.class, type));
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static boolean contains(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase());
    }
}
