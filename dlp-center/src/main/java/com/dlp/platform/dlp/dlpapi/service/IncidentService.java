package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.AlertApi.Alert;
import com.dlp.platform.dlp.dlpapi.api.IncidentApi.CreateIncidentRequest;
import com.dlp.platform.dlp.dlpapi.api.IncidentApi.Incident;
import com.dlp.platform.dlp.dlpapi.api.IncidentApi.IncidentAlertsResult;
import com.dlp.platform.dlp.dlpapi.api.IncidentApi.IncidentCreateResult;
import com.dlp.platform.dlp.dlpapi.api.IncidentApi.IncidentListResult;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.IncidentAlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.IncidentAlertJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.IncidentEntity;
import com.dlp.platform.dlp.dlpapi.repository.IncidentJpaRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 安全事件（案件）服务（对接 /dlp/incidents/*）。
 * 案件 = JPA（PostgreSQL）；可由告警聚合建案（写 dlp_incident_alerts 关联）或手动建案。
 */
@Service
public class IncidentService {

    private final IncidentJpaRepository repo;
    private final IncidentAlertJpaRepository linkRepo;
    private final AlertService alertService;
    private final TenantGuard guard;

    public IncidentService(IncidentJpaRepository repo, IncidentAlertJpaRepository linkRepo,
                           AlertService alertService, TenantGuard guard) {
        this.repo = repo;
        this.linkRepo = linkRepo;
        this.alertService = alertService;
        this.guard = guard;
    }

    public IncidentListResult list(String severity, String status, String keyword,
                                   Integer page, Integer pageSize) {
        String tenantId = guard.currentTenantId();
        List<IncidentEntity> filtered = repo.findByTenantId(tenantId).stream()
                .filter(e -> severity == null || severity.isBlank() || severity.equalsIgnoreCase(e.getSeverity()))
                .filter(e -> status == null || status.isBlank() || status.equalsIgnoreCase(e.getStatus()))
                .filter(e -> keyword == null || keyword.isBlank()
                        || contains(e.getTitle(), keyword) || contains(e.getAssignee(), keyword))
                .sorted(Comparator.comparing(IncidentEntity::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Incident> items = filtered.stream().skip((long) (p - 1) * s).limit(s).map(this::toDto).toList();
        return new IncidentListResult(items, total);
    }

    public Incident detail(String id) {
        return toDto(requireOwned(id));
    }

    public IncidentCreateResult create(CreateIncidentRequest req) {
        if (req == null || req.title() == null || req.title().isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "title 不能为空");
        }
        IncidentEntity e = new IncidentEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(guard.currentTenantId());
        e.setTitle(req.title());
        e.setDescription(req.description());
        e.setAssignee("admin");
        Instant now = Instant.now();
        e.setCreatedAt(now);
        e.setUpdatedAt(now);

        if (req.alertIds() != null && !req.alertIds().isEmpty()) {
            // 由告警聚合建案
            List<AlertEntity> alerts = req.alertIds().stream()
                    .map(aid -> {
                        try {
                            return alertService.requireOwned(aid);
                        } catch (Exception ex) {
                            return null;
                        }
                    })
                    .filter(java.util.Objects::nonNull).toList();
            e.setSeverity(maxSeverity(alerts, req.severity()));
            e.setRiskScore(riskFor(alerts));
            e.setAlertCount(alerts.size());
            e.setDuration(Duration.ofMinutes(60L * alerts.size()).toString().substring(2).toLowerCase());
            e.setStatus("open");
            repo.save(e);
            for (AlertEntity a : alerts) {
                linkRepo.save(new IncidentAlertEntity(e.getId(), a.getId()));
            }
        } else {
            // 手动建案
            e.setSeverity(req.severity() == null ? "medium" : req.severity());
            e.setRiskScore((double) riskBase(req.severity()));
            e.setAlertCount(0);
            e.setStatus("open");
            e.setDuration("PT0S");
            repo.save(e);
        }
        return new IncidentCreateResult(e.getId(), e.getTitle(), e.getSeverity(),
                e.getStatus(), e.getCreatedAt().toString());
    }

    public IncidentAlertsResult alerts(String id, Integer page, Integer pageSize) {
        requireOwned(id);
        List<AlertEntity> items = linkRepo.findByIncidentId(id).stream()
                .map(IncidentAlertEntity::getAlertId)
                .map(aid -> {
                    try {
                        return alertService.requireOwned(aid);
                    } catch (Exception ex) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparing(AlertEntity::getTime, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long total = items.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Alert> pageItems = items.stream().skip((long) (p - 1) * s).limit(s)
                .map(alertService::toDto).toList();
        return new IncidentAlertsResult(pageItems, total);
    }

    public Map<String, Object> assign(String id, String assignee) {
        IncidentEntity e = requireOwned(id);
        e.setAssignee(assignee);
        e.setUpdatedAt(Instant.now());
        if ("open".equalsIgnoreCase(e.getStatus())) {
            e.setStatus("investigating");
        }
        repo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    public Map<String, Object> updateStatus(String id, String status) {
        IncidentEntity e = requireOwned(id);
        e.setStatus(status);
        e.setUpdatedAt(Instant.now());
        repo.save(e);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    // ---- helpers ----

    private IncidentEntity requireOwned(String id) {
        IncidentEntity e = repo.findById(id)
                .orElseThrow(() -> new NotFoundException("事件不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    private Incident toDto(IncidentEntity e) {
        return new Incident(e.getId(), e.getTitle(), e.getSeverity(), e.getStatus(), e.getAssignee(),
                e.getCreatedAt() == null ? null : e.getCreatedAt().toString(),
                e.getUpdatedAt() == null ? null : e.getUpdatedAt().toString(),
                e.getDuration(), e.getAlertCount() == null ? 0 : e.getAlertCount(),
                e.getDescription(), e.getRiskScore());
    }

    private static String maxSeverity(List<AlertEntity> alerts, String fallback) {
        int best = rank(fallback);
        for (AlertEntity a : alerts) {
            int r = rank(a.getSeverity());
            if (r > best) best = r;
        }
        return unrank(best);
    }

    private static int rank(String severity) {
        if (severity == null) return 1;
        return switch (severity.toLowerCase()) {
            case "critical" -> 4;
            case "high" -> 3;
            case "medium" -> 2;
            case "low" -> 1;
            default -> 1;
        };
    }

    private static String unrank(int r) {
        return switch (r) {
            case 4 -> "critical";
            case 3 -> "high";
            case 2 -> "medium";
            default -> "low";
        };
    }

    private static double riskFor(List<AlertEntity> alerts) {
        if (alerts.isEmpty()) return 0;
        double base = 0;
        for (AlertEntity a : alerts) base += riskBase(a.getSeverity());
        return Math.min(100.0, Math.round(base / alerts.size()) + alerts.size() * 5);
    }

    private static int riskBase(String severity) {
        if (severity == null) return 30;
        return switch (severity.toLowerCase()) {
            case "critical" -> 90;
            case "high" -> 70;
            case "medium" -> 50;
            default -> 30;
        };
    }

    private static boolean contains(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase());
    }
}
