package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.AlertComment;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.AlertGroup;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.AlertGroupDetail;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.AlertGroupListResult;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.AlertGroupMember;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.AlertTimeline;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.AnalystWorkload;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.DisposalReport;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.GroupStats;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.SlaStats;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.WorkbenchAlert;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi.WorkbenchData;
import com.dlp.platform.dlp.dlpapi.repository.AlertCommentEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertCommentJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertGroupEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertGroupJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.AlertTimelineEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertTimelineJpaRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 告警工作流服务（对接 /dlp/alerts 的 workbench/sla-stats/groups/timeline/comments/close）。
 * 与 {@link AlertService} 共用 dlp_alerts/dlp_alert_groups/dlp_alert_comments/dlp_alert_timeline 表。
 */
@Service
public class AlertWorkflowService {

    private final AlertGroupJpaRepository groupRepo;
    private final AlertTimelineJpaRepository timelineRepo;
    private final AlertCommentJpaRepository commentRepo;
    private final AlertService alertService;
    private final TenantGuard guard;
    private final JsonSupport json;

    public AlertWorkflowService(AlertGroupJpaRepository groupRepo, AlertTimelineJpaRepository timelineRepo,
                                AlertCommentJpaRepository commentRepo, AlertService alertService,
                                TenantGuard guard, JsonSupport json) {
        this.groupRepo = groupRepo;
        this.timelineRepo = timelineRepo;
        this.commentRepo = commentRepo;
        this.alertService = alertService;
        this.guard = guard;
        this.json = json;
    }

    public WorkbenchData workbench() {
        String tenantId = guard.currentTenantId();
        List<AlertEntity> all = alertService.allForTenant();
        List<AlertEntity> mine = all.stream()
                .filter(e -> "admin".equals(e.getAssignee()))
                .filter(e -> !"closed".equalsIgnoreCase(e.getStatus()))
                .sorted(Comparator.comparing(AlertEntity::getSlaDeadline, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        List<WorkbenchAlert> myAlerts = mine.stream().map(this::toWorkbenchAlert).toList();

        // 团队负载：按 assignee 聚合
        Map<String, long[]> wl = new LinkedHashMap<>();
        for (AlertEntity e : all) {
            String a = e.getAssignee() == null ? "未分配" : e.getAssignee();
            long[] c = wl.computeIfAbsent(a, k -> new long[]{0, 0});
            if ("closed".equalsIgnoreCase(e.getStatus())) {
                c[1]++;
            } else {
                c[0]++;
            }
        }
        List<AnalystWorkload> teamWorkload = wl.entrySet().stream()
                .map(en -> new AnalystWorkload(en.getKey(), avatar(en.getKey()),
                        (int) en.getValue()[0], (int) en.getValue()[1]))
                .toList();
        return new WorkbenchData(slaStats(), myAlerts, teamWorkload);
    }

    public SlaStats slaStats() {
        List<AlertEntity> all = alertService.allForTenant();
        long total = all.size();
        if (total == 0) {
            return new SlaStats(0, 0, 0, 0, 0, 0, 0, 0);
        }
        // mttd：created_at - time（检测时延，分钟）
        double mttd = avgMinutes(all, e -> e.getCreatedAt() != null && e.getTime() != null
                ? Duration.between(e.getTime(), e.getCreatedAt()).toMinutes() : null);
        // mtta：updated_at - created_at（近似处置响应，分钟），仅分配过的告警
        double mtta = avgMinutes(all.stream().filter(e -> e.getAssignee() != null).toList(),
                e -> e.getUpdatedAt() != null && e.getCreatedAt() != null
                        ? Duration.between(e.getCreatedAt(), e.getUpdatedAt()).toMinutes() : null);
        // mttr：closed_at - created_at（处置时长，分钟），仅关闭的告警
        List<AlertEntity> closed = all.stream().filter(e -> "closed".equalsIgnoreCase(e.getStatus())).toList();
        double mttr = avgMinutes(closed, e -> e.getClosedAt() != null && e.getCreatedAt() != null
                ? Duration.between(e.getCreatedAt(), e.getClosedAt()).toMinutes() : null);
        double disposalRate = total == 0 ? 0 : Math.round(closed.size() * 10000.0 / total) / 100.0;
        return new SlaStats(mttd, mtta, mttr, disposalRate, 0, 0, 0, 0);
    }

    public AlertGroupListResult groups(String status, String severity, String keyword,
                                      Integer page, Integer pageSize) {
        String tenantId = guard.currentTenantId();
        List<AlertGroupEntity> filtered = groupRepo.findByTenantId(tenantId).stream()
                .filter(g -> status == null || status.isBlank() || status.equalsIgnoreCase(g.getStatus()))
                .filter(g -> severity == null || severity.isBlank() || severity.equalsIgnoreCase(g.getSeverity()))
                .filter(g -> keyword == null || keyword.isBlank()
                        || contains(g.getTitle(), keyword) || contains(g.getRuleName(), keyword))
                .sorted(Comparator.comparing(AlertGroupEntity::getLastTime, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<AlertGroup> items = filtered.stream().skip((long) (p - 1) * s).limit(s).map(this::toGroupDto).toList();
        long totalAlerts = filtered.stream().mapToInt(g -> g.getMemberCount() == null ? 0 : g.getMemberCount()).sum();
        long openGroups = filtered.stream().filter(g -> "open".equalsIgnoreCase(g.getStatus())).count();
        long reducedAlerts = Math.max(0, totalAlerts - filtered.size());
        double aggRate = filtered.isEmpty() ? 0 : Math.round(reducedAlerts * 10000.0 / Math.max(1, totalAlerts)) / 100.0;
        GroupStats stats = new GroupStats(filtered.size(), openGroups, totalAlerts, aggRate, reducedAlerts);
        return new AlertGroupListResult(items, total, stats);
    }

    public AlertGroupDetail groupDetail(String id) {
        AlertGroupEntity g = requireGroup(id);
        List<AlertGroupMember> members = alertService.groupMembers(id).stream()
                .map(alertService::toMember).toList();
        return new AlertGroupDetail(g.getId(), g.getTitle(), g.getSeverity(), g.getRuleName(),
                g.getMemberCount() == null ? 0 : g.getMemberCount(),
                g.getFirstTime() == null ? null : g.getFirstTime().toString(),
                g.getLastTime() == null ? null : g.getLastTime().toString(),
                json.parseStringList(g.getEntities()), g.getStatus(), g.getAggregationKey(), members);
    }

    public Map<String, Object> assign(String id, String assignee) {
        if (assignee == null || assignee.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "assignee 不能为空");
        }
        AlertEntity e = alertService.requireOwned(id);
        String previous = e.getAssignee();
        e.setAssignee(assignee);
        e.setUpdatedAt(Instant.now());
        alertService.save(e);
        alertService.addTimeline(id, "assign", "admin",
                "分配：" + (previous == null ? "未分配" : previous) + " → " + assignee);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    public Map<String, Object> transfer(String id, String transferTo, String reason) {
        if (transferTo == null || transferTo.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "transferTo 不能为空");
        }
        AlertEntity e = alertService.requireOwned(id);
        String previous = e.getAssignee();
        e.setAssignee(transferTo);
        e.setUpdatedAt(Instant.now());
        alertService.save(e);
        alertService.addTimeline(id, "transfer", "admin",
                "转派：" + (previous == null ? "未分配" : previous) + " → " + transferTo
                        + (reason == null || reason.isBlank() ? "" : "（" + reason + "）"));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    public List<AlertTimeline> timeline(String id) {
        alertService.requireOwned(id);
        return timelineRepo.findByAlertId(id).stream()
                .sorted(Comparator.comparing(AlertTimelineEntity::getTime))
                .map(this::toTimelineDto).toList();
    }

    public AlertComment addComment(String id, String content, List<String> mentions) {
        if (content == null || content.isBlank()) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "content 不能为空");
        }
        alertService.requireOwned(id);
        AlertCommentEntity c = new AlertCommentEntity();
        c.setId(UUID.randomUUID().toString());
        c.setTenantId(guard.currentTenantId());
        c.setAlertId(id);
        c.setAuthor("admin");
        c.setContent(content);
        c.setMentions(json.toJson(mentions == null ? List.of() : mentions));
        c.setTime(Instant.now());
        commentRepo.save(c);
        alertService.addTimeline(id, "comment", "admin", content);
        return new AlertComment(c.getId(), c.getAuthor(), avatar(c.getAuthor()),
                content, mentions == null ? List.of() : mentions, c.getTime().toString());
    }

    public Map<String, Object> close(String id, DisposalReport report) {
        AlertEntity e = alertService.requireOwned(id);
        e.setStatus("closed");
        e.setClosedAt(Instant.now());
        e.setUpdatedAt(Instant.now());
        e.setDisposalReport(json.toJson(report));
        alertService.save(e);
        alertService.addTimeline(id, "close", "admin",
                "关闭：" + (report == null ? "" : report.conclusion()));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        return r;
    }

    // ---- helpers ----

    private AlertGroupEntity requireGroup(String id) {
        AlertGroupEntity g = groupRepo.findById(id)
                .orElseThrow(() -> new NotFoundException("告警分组不存在：" + id));
        guard.requireTenantMatch(g.getTenantId());
        return g;
    }

    private AlertGroup toGroupDto(AlertGroupEntity g) {
        return new AlertGroup(g.getId(), g.getTitle(), g.getSeverity(), g.getRuleName(),
                g.getMemberCount() == null ? 0 : g.getMemberCount(),
                g.getFirstTime() == null ? null : g.getFirstTime().toString(),
                g.getLastTime() == null ? null : g.getLastTime().toString(),
                json.parseStringList(g.getEntities()), g.getStatus(), g.getAggregationKey());
    }

    private AlertTimeline toTimelineDto(AlertTimelineEntity t) {
        return new AlertTimeline(t.getId(), t.getType(), t.getOperator(), t.getOperatorAvatar(),
                t.getContent(), json.parseStringList(t.getMentions()),
                t.getTime() == null ? null : t.getTime().toString());
    }

    private WorkbenchAlert toWorkbenchAlert(AlertEntity e) {
        long remaining = e.getSlaDeadline() == null ? 0
                : Math.max(0, Duration.between(Instant.now(), e.getSlaDeadline()).toMinutes());
        return new WorkbenchAlert(e.getId(), e.getTitle(), e.getSeverity(),
                e.getSlaDeadline() == null ? null : e.getSlaDeadline().toString(),
                remaining,
                e.getCreatedAt() == null ? null : e.getCreatedAt().toString(),
                e.getAssignee());
    }

    private static double avgMinutes(List<AlertEntity> list,
                                    java.util.function.Function<AlertEntity, Long> fn) {
        List<Long> vals = new ArrayList<>();
        for (AlertEntity e : list) {
            Long v = fn.apply(e);
            if (v != null && v >= 0) vals.add(v);
        }
        if (vals.isEmpty()) return 0;
        double sum = 0;
        for (Long v : vals) sum += v;
        return Math.round(sum * 100.0 / vals.size()) / 100.0;
    }

    private static String avatar(String name) {
        return name == null ? null : "/avatars/" + name.toLowerCase() + ".png";
    }

    private static boolean contains(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase());
    }
}
