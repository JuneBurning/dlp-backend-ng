package com.dlp.platform.platformmgmt.auth.service;

import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.platformmgmt.auth.api.AuditLogApi;
import com.dlp.platform.platformmgmt.auth.api.AuditLogApi.AuditLogEntryDto;
import com.dlp.platform.platformmgmt.auth.repository.AuditLogEntity;
import com.dlp.platform.platformmgmt.auth.repository.AuditLogJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 审计日志服务（对接 /dlp/audit-logs、/stats、/export）。
 * 写入按给定的 tenantId（登录/刷新等公共路径无 TenantContext 时显式传入）或上下文租户。
 */
@Service
public class AuditLogService {

    private final AuditLogJpaRepository repo;
    private final ObjectMapper objectMapper;

    public AuditLogService(AuditLogJpaRepository repo, ObjectMapper objectMapper) {
        this.repo = repo;
        this.objectMapper = objectMapper;
    }

    /** 审计事实。tenantId 为 null 时用上下文租户（缺失用 "system"）。 */
    public record AuditFact(
            String tenantId,
            String operator,
            String operatorIp,
            String operationType,
            String operationTarget,
            String result,
            String errorMessage,
            Object before,
            Object after,
            String sessionId,
            String userAgent
    ) {
        public static AuditFact success(String tenantId, String operator, String ip, String ua,
                                        String type, String target, Object before, Object after) {
            return new AuditFact(tenantId, operator, ip, type, target, "success", null, before, after, null, ua);
        }

        public static AuditFact failure(String tenantId, String operator, String ip, String ua,
                                       String type, String target, String error) {
            return new AuditFact(tenantId, operator, ip, type, target, "failure", error, null, null, null, ua);
        }
    }

    public void record(AuditFact f) {
        AuditLogEntity e = new AuditLogEntity();
        e.setId(UUID.randomUUID().toString());
        e.setTenantId(resolveTenantId(f.tenantId()));
        e.setTime(Instant.now());
        e.setOperator(f.operator());
        e.setOperatorIp(f.operatorIp());
        e.setOperationType(f.operationType());
        e.setOperationTarget(f.operationTarget());
        e.setResult(f.result());
        e.setErrorMessage(f.errorMessage());
        e.setBeforeSnapshot(toJson(f.before()));
        e.setAfterSnapshot(toJson(f.after()));
        e.setSessionId(f.sessionId());
        e.setUserAgent(f.userAgent());
        repo.save(e);
    }

    public AuditLogApi.AuditLogListResult list(int page, int pageSize, Instant start, Instant end,
                                                String operator, String operationType, String result, String riskLevel) {
        String tenantId = resolveTenantId(null);
        List<AuditLogEntity> filtered = repo.findByTenantId(tenantId).stream()
                .filter(e -> start == null || !e.getTime().isBefore(start))
                .filter(e -> end == null || !e.getTime().isAfter(end))
                .filter(e -> operator == null || operator.isBlank() || e.getOperator().toLowerCase().contains(operator.toLowerCase()))
                .filter(e -> operationType == null || operationType.isBlank() || e.getOperationType().equalsIgnoreCase(operationType))
                .filter(e -> result == null || result.isBlank() || e.getResult().equalsIgnoreCase(result))
                .filter(e -> "high_risk".equalsIgnoreCase(riskLevel) ? "failure".equalsIgnoreCase(e.getResult()) : true)
                .sorted(Comparator.comparing(AuditLogEntity::getTime).reversed())
                .toList();
        long total = filtered.size();
        int p = page <= 0 ? 1 : page;
        int s = pageSize <= 0 ? 20 : Math.min(100, pageSize);
        List<AuditLogEntryDto> items = filtered.stream()
                .skip((long) (p - 1) * s).limit(s)
                .map(this::toDto).toList();
        return new AuditLogApi.AuditLogListResult(items, total, p, s);
    }

    public AuditLogApi.AuditLogStats stats(Instant start, Instant end) {
        String tenantId = resolveTenantId(null);
        List<AuditLogEntity> all = repo.findByTenantId(tenantId).stream()
                .filter(e -> start == null || !e.getTime().isBefore(start))
                .filter(e -> end == null || !e.getTime().isAfter(end))
                .toList();
        long total = all.size();
        long failures = all.stream().filter(e -> "failure".equalsIgnoreCase(e.getResult())).count();
        double rate = total == 0 ? 0.0 : (double) failures / total;

        // 类型分布
        Map<String, Long> byType = new HashMap<>();
        for (AuditLogEntity e : all) {
            byType.merge(e.getOperationType(), 1L, Long::sum);
        }
        List<AuditLogApi.AuditLogTypeDistribution> dist = new ArrayList<>();
        for (var entry : byType.entrySet()) {
            double pct = total == 0 ? 0.0 : (double) entry.getValue() / total * 100;
            dist.add(new AuditLogApi.AuditLogTypeDistribution(entry.getKey(), labelOf(entry.getKey()), entry.getValue(), pct));
        }
        dist.sort(Comparator.comparingLong(AuditLogApi.AuditLogTypeDistribution::count).reversed());

        // 高危操作者：按 operator 聚合
        Map<String, long[]> perOp = new HashMap<>(); // [total, failures]
        Map<String, Instant> lastActive = new HashMap<>();
        for (AuditLogEntity e : all) {
            long[] arr = perOp.computeIfAbsent(e.getOperator(), k -> new long[2]);
            arr[0]++;
            if ("failure".equalsIgnoreCase(e.getResult())) arr[1]++;
            Instant t = lastActive.get(e.getOperator());
            if (t == null || e.getTime().isAfter(t)) lastActive.put(e.getOperator(), e.getTime());
        }
        List<AuditLogApi.AuditLogRiskyOperator> risky = new ArrayList<>();
        perOp.forEach((op, arr) -> {
            double fr = arr[0] == 0 ? 0 : (double) arr[1] / arr[0];
            risky.add(new AuditLogApi.AuditLogRiskyOperator(op, arr[1], arr[1], fr, fr * 100,
                    lastActive.get(op) == null ? null : lastActive.get(op).toString()));
        });
        risky.sort(Comparator.comparingDouble(AuditLogApi.AuditLogRiskyOperator::riskScore).reversed());

        // 7 天趋势
        AuditLogApi.AuditLogStatsTrend trend = trend7d(all);

        return new AuditLogApi.AuditLogStats(
                total, failures, rate, failures, perOp.size(), 0,
                trend, dist, risky.stream().limit(10).toList());
    }

    public String exportCsv(Instant start, Instant end, String operator, String operationType, String result, String riskLevel) {
        AuditLogApi.AuditLogListResult r = list(1, Integer.MAX_VALUE, start, end, operator, operationType, result, riskLevel);
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println("id,time,operator,operatorIp,operationType,operationTarget,result,errorMessage,sessionId,userAgent");
        for (AuditLogEntryDto e : r.items()) {
            pw.println(csv(e.id()) + "," + csv(e.time()) + "," + csv(e.operator()) + "," + csv(e.operatorIp())
                    + "," + csv(e.operationType()) + "," + csv(e.operationTarget()) + "," + csv(e.result())
                    + "," + csv(e.errorMessage()) + "," + csv(e.sessionId()) + "," + csv(e.userAgent()));
        }
        pw.flush();
        return sw.toString();
    }

    private AuditLogApi.AuditLogStatsTrend trend7d(List<AuditLogEntity> all) {
        ZoneId zone = ZoneId.of("UTC");
        LocalDate today = LocalDate.now(zone);
        List<String> dates = new ArrayList<>();
        List<Long> success = new ArrayList<>();
        List<Long> failure = new ArrayList<>();
        Map<LocalDate, long[]> agg = new HashMap<>();
        for (AuditLogEntity e : all) {
            LocalDate d = e.getTime().atZone(zone).toLocalDate();
            long[] arr = agg.computeIfAbsent(d, k -> new long[2]);
            if ("failure".equalsIgnoreCase(e.getResult())) arr[1]++; else arr[0]++;
        }
        for (int i = 6; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            long[] arr = agg.getOrDefault(d, new long[2]);
            dates.add(d.toString());
            success.add(arr[0]);
            failure.add(arr[1]);
        }
        return new AuditLogApi.AuditLogStatsTrend(dates, success, failure);
    }

    private AuditLogEntryDto toDto(AuditLogEntity e) {
        return new AuditLogEntryDto(
                e.getId(),
                e.getTime() == null ? null : e.getTime().toString(),
                e.getOperator(),
                e.getOperatorIp(),
                e.getOperationType(),
                e.getOperationTarget(),
                e.getResult(),
                e.getErrorMessage(),
                parseJson(e.getBeforeSnapshot()),
                parseJson(e.getAfterSnapshot()),
                e.getSessionId(),
                e.getUserAgent()
        );
    }

    private Object parseJson(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(s, Object.class);
        } catch (Exception ex) {
            return s;
        }
    }

    private String toJson(Object o) {
        if (o == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception ex) {
            return null;
        }
    }

    private String resolveTenantId(String explicit) {
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        var ctx = TenantContextHolder.get();
        return ctx != null ? ctx.getTenantId() : "system";
    }

    private String labelOf(String type) {
        if (type == null) return "";
        return switch (type) {
            case "login" -> "登录";
            case "logout" -> "登出";
            case "create_user" -> "创建用户";
            case "update_user" -> "更新用户";
            case "delete_user" -> "删除用户";
            case "create_tenant" -> "创建租户";
            case "update_tenant" -> "更新租户";
            case "delete_tenant" -> "删除租户";
            case "create_role" -> "创建角色";
            default -> type;
        };
    }

    private String csv(String v) {
        if (v == null) return "";
        String s = v.replace("\"", "\"\"");
        return "\"" + s + "\"";
    }
}
