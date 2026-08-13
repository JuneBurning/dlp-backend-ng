package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.NotFoundException;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.AlertApi.Alert;
import com.dlp.platform.dlp.dlpapi.api.AlertApi.AlertListResult;
import com.dlp.platform.dlp.dlpapi.api.AlertWorkflowApi;
import com.dlp.platform.dlp.dlpapi.repository.AlertEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertJpaRepository;
import com.dlp.platform.dlp.dlpapi.repository.AlertTimelineEntity;
import com.dlp.platform.dlp.dlpapi.repository.AlertTimelineJpaRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 告警队列服务（对接 /dlp/alerts 的 list/detail/status/batch）。
 * 工作流端点（assign/transfer/timeline/comments/close/workbench/sla/groups）见 {@link AlertWorkflowService}。
 * 告警 = JPA（PostgreSQL 分析师工作面）。
 */
@Service
public class AlertService {

    private final AlertJpaRepository repo;
    private final AlertTimelineJpaRepository timelineRepo;
    private final TenantGuard guard;
    private final JsonSupport json;

    public AlertService(AlertJpaRepository repo, AlertTimelineJpaRepository timelineRepo,
                        TenantGuard guard, JsonSupport json) {
        this.repo = repo;
        this.timelineRepo = timelineRepo;
        this.guard = guard;
        this.json = json;
    }

    public AlertListResult list(String severity, String status, String keyword,
                               String startTime, String endTime, Integer page, Integer pageSize) {
        String tenantId = guard.currentTenantId();
        List<AlertEntity> filtered = repo.findByTenantId(tenantId).stream()
                .filter(e -> severity == null || severity.isBlank() || severity.equalsIgnoreCase(e.getSeverity()))
                .filter(e -> status == null || status.isBlank() || status.equalsIgnoreCase(e.getStatus()))
                .filter(e -> keyword == null || keyword.isBlank()
                        || contains(e.getTitle(), keyword) || contains(e.getUserAccount(), keyword)
                        || contains(e.getHostname(), keyword) || contains(e.getRuleName(), keyword))
                .filter(e -> startTime == null || startTime.isBlank()
                        || (e.getTime() != null && e.getTime().toString().compareTo(startTime) >= 0))
                .filter(e -> endTime == null || endTime.isBlank()
                        || (e.getTime() != null && e.getTime().toString().compareTo(endTime) <= 0))
                .sorted(Comparator.comparing(AlertEntity::getTime, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long total = filtered.size();
        int p = page == null || page <= 0 ? 1 : page;
        int s = pageSize == null || pageSize <= 0 ? Math.max(1, (int) total) : Math.min(100, pageSize);
        List<Alert> items = filtered.stream().skip((long) (p - 1) * s).limit(s).map(this::toDto).toList();
        return new AlertListResult(items, total);
    }

    public Alert detail(String id) {
        return toDto(requireOwned(id));
    }

    public Map<String, Object> updateStatus(String id, String status) {
        AlertEntity e = requireOwned(id);
        String previous = e.getStatus();
        e.setStatus(status);
        e.setUpdatedAt(Instant.now());
        if ("closed".equalsIgnoreCase(status)) {
            e.setClosedAt(Instant.now());
        }
        repo.save(e);
        addTimeline(e.getId(), "status_change", "admin",
                "状态变更：" + previous + " → " + status);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("id", id);
        r.put("status", status);
        r.put("success", true);
        return r;
    }

    public Map<String, Object> batch(List<String> ids, String action) {
        if (ids == null) {
            throw new ValidationException(ErrorCode.MISSING_PARAMETER, "ids 不能为空");
        }
        int success = 0;
        for (String id : ids) {
            try {
                if ("close".equalsIgnoreCase(action) || "closed".equalsIgnoreCase(action)) {
                    AlertEntity e = requireOwned(id);
                    e.setStatus("closed");
                    e.setClosedAt(Instant.now());
                    e.setUpdatedAt(Instant.now());
                    repo.save(e);
                    addTimeline(id, "close", "admin", "批量关闭");
                } else if ("investigate".equalsIgnoreCase(action) || "investigating".equalsIgnoreCase(action)) {
                    AlertEntity e = requireOwned(id);
                    e.setStatus("investigating");
                    e.setUpdatedAt(Instant.now());
                    repo.save(e);
                    addTimeline(id, "status_change", "admin", "批量转调查");
                } else {
                    // 未知动作：忽略
                }
                success++;
            } catch (Exception ex) {
                // 单条失败继续
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", success);
        r.put("failed", ids.size() - success);
        r.put("action", action);
        return r;
    }

    /** 供 IncidentService 建案时调用：校验告警归属并返回实体。 */
    public AlertEntity requireOwned(String id) {
        AlertEntity e = repo.findById(id)
                .orElseThrow(() -> new NotFoundException("告警不存在：" + id));
        guard.requireTenantMatch(e.getTenantId());
        return e;
    }

    public Alert toDto(AlertEntity e) {
        return new Alert(
                e.getId(), e.getSeverity(), e.getTitle(), e.getUserAccount(), e.getHostname(),
                e.getSource(), e.getTime() == null ? null : e.getTime().toString(),
                e.getStatus(), e.getDescription(), e.getFilePath(), e.getFileSize(),
                e.getDestUrl(), e.getRuleId(), e.getRuleName());
    }

    /** 供 AlertWorkflowService 复用：写一条时间线。 */
    public void addTimeline(String alertId, String type, String operator, String content) {
        AlertTimelineEntity t = new AlertTimelineEntity();
        t.setId(UUID.randomUUID().toString());
        t.setTenantId(guard.currentTenantId());
        t.setAlertId(alertId);
        t.setType(type);
        t.setOperator(operator);
        t.setContent(content);
        t.setMentions(json.toJson(List.of()));
        t.setTime(Instant.now());
        timelineRepo.save(t);
    }

    /** 供 AlertWorkflowService 复用：持久化告警变更。 */
    public void save(AlertEntity e) {
        repo.save(e);
    }

    /** 供 AlertWorkflowService 复用：取本租户全部告警。 */
    public List<AlertEntity> allForTenant() {
        return repo.findByTenantId(guard.currentTenantId());
    }

    /** 供 AlertWorkflowService 复用：取分组成员告警。 */
    public List<AlertEntity> groupMembers(String groupId) {
        return repo.findByTenantIdAndGroupId(guard.currentTenantId(), groupId);
    }

    /** 供 AlertWorkflowService 复用：取某分析师未关闭告警。 */
    public List<AlertEntity> assignedOpen(String assignee) {
        return repo.findByTenantIdAndAssignee(guard.currentTenantId(), assignee).stream()
                .filter(e -> !"closed".equalsIgnoreCase(e.getStatus())).toList();
    }

    public AlertWorkflowApi.AlertGroupMember toMember(AlertEntity e) {
        return new AlertWorkflowApi.AlertGroupMember(
                e.getId(), e.getSeverity(), e.getTitle(), e.getUserAccount(), e.getHostname(),
                e.getSource(), e.getTime() == null ? null : e.getTime().toString(),
                e.getStatus(), e.getRuleName());
    }

    private static boolean contains(String hay, String needle) {
        return hay != null && needle != null && hay.toLowerCase().contains(needle.toLowerCase());
    }
}
