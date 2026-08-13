package com.dlp.platform.aidr.repository;

import com.dlp.platform.aidr.domain.AccessLog;
import com.dlp.platform.aidr.domain.AiApp;

import java.util.List;

/**
 * AIDR 存储抽象（design.md §3.10：aidr 访问日志走 ES）。
 * AI 应用清单 + 访问日志，按 tenantId 隔离。
 * <p>实现：{@link InMemoryAidrStore}（默认）/ {@code OpenSearchAidrStore}（{@code dlp.aidr.store=opensearch}）。
 */
public interface AidrStore {

    /** 登记 AI 应用。 */
    void putApp(AiApp app);

    /** 列某租户的 AI 应用。 */
    List<AiApp> findApps(String tenantId);

    /** 登记访问日志。 */
    void putLog(AccessLog log);

    /** 列某租户的访问日志（按时间倒序）。 */
    List<AccessLog> findLogs(String tenantId);
}
