package com.dlp.platform.common.retention;

import com.dlp.platform.common.api.ErrorCode;
import com.dlp.platform.common.exception.ValidationException;
import com.dlp.platform.common.storage.RetentionStore;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * 数据保留与冷热分层服务（Req 16.1–16.6）。
 * - purge：达到保留期后清理（24h 清理窗口，Req 16.2）
 * - tiering：热→温（超 Hot_Tier_Days）、温→冷（超 Warm_Tier_Days 且 > Hot_Tier_Days）迁移
 * - 未配置时应用平台默认保留策略（Req 16.6）
 */
public class RetentionService {

    /** 平台默认保留天数（Req 16.6：租户未配置时应用默认）。 */
    public static final int DEFAULT_RETENTION_DAYS = 90;
    public static final int DEFAULT_HOT_TIER_DAYS = 7;
    public static final int DEFAULT_WARM_TIER_DAYS = 30;
    private static final int MIN_RETENTION = 1;
    private static final int MAX_RETENTION = 3650;

    private final RetentionStore store;

    public RetentionService(RetentionStore store) {
        this.store = store;
    }

    /** 校验保留天数 ∈ [1,3650]（Req 16.1）。 */
    private static int validatedDays(Integer days, int fallback) {
        int d = days == null ? fallback : days;
        if (d < MIN_RETENTION || d > MAX_RETENTION) {
            throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE,
                    "保留天数必须在 " + MIN_RETENTION + "-" + MAX_RETENTION + " 之间，实际：" + d);
        }
        return d;
    }

    /** 清理超过保留期的记录，返回清理条数。retentionDays 为 null 时用默认（Req 16.6）。 */
    public long purge(String tenantId, Integer retentionDays) {
        int days = validatedDays(retentionDays, DEFAULT_RETENTION_DAYS);
        Instant cutoff = Instant.now().minus(days, ChronoUnit.DAYS);
        return store.purgeOlderThan(tenantId, cutoff);
    }

    /** 超过保留期但尚未清理的记录数。 */
    public long countExpired(String tenantId, Integer retentionDays) {
        int days = validatedDays(retentionDays, DEFAULT_RETENTION_DAYS);
        Instant cutoff = Instant.now().minus(days, ChronoUnit.DAYS);
        return store.countOlderThan(tenantId, cutoff);
    }

    /** 热层迁移候选（数据年龄超过 hotDays，Req 16.3）。 */
    public long warmTierCandidates(String tenantId, Integer hotDays) {
        int days = validatedDays(hotDays, DEFAULT_HOT_TIER_DAYS);
        return store.countOlderThan(tenantId, Instant.now().minus(days, ChronoUnit.DAYS));
    }

    /** 冷层迁移候选（数据年龄超过 warmDays，Req 16.4）。 */
    public long coldTierCandidates(String tenantId, Integer warmDays) {
        int days = validatedDays(warmDays, DEFAULT_WARM_TIER_DAYS);
        return store.countOlderThan(tenantId, Instant.now().minus(days, ChronoUnit.DAYS));
    }

    /** 执行热→温迁移（数据年龄超 hotDays），返回迁移条数。失败抛异常（由调度层重试）。 */
    public long migrateToWarm(String tenantId, Integer hotDays) {
        int days = validatedDays(hotDays, DEFAULT_HOT_TIER_DAYS);
        return store.migrateOlderThan(tenantId, Instant.now().minus(days, ChronoUnit.DAYS), "warm");
    }

    /** 执行温→冷迁移（数据年龄超 warmDays，且 warmDays > hotDays，Req 16.4）。 */
    public long migrateToCold(String tenantId, Integer hotDays, Integer warmDays) {
        int hot = validatedDays(hotDays, DEFAULT_HOT_TIER_DAYS);
        int warm = validatedDays(warmDays, DEFAULT_WARM_TIER_DAYS);
        if (warm <= hot) {
            throw new ValidationException(ErrorCode.PARAMETER_OUT_OF_RANGE,
                    "Warm_Tier_Days 必须大于 Hot_Tier_Days：warm=" + warm + " hot=" + hot);
        }
        return store.migrateOlderThan(tenantId, Instant.now().minus(warm, ChronoUnit.DAYS), "cold");
    }

    /** 查询某记录当前所在层。 */
    public String tierOf(String tenantId, String eventId) {
        return store.tierOf(tenantId, eventId);
    }
}
