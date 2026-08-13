package com.dlp.platform.ingest.registry;

import com.dlp.platform.ingest.domain.AgentConfig;
import com.dlp.platform.ingest.domain.AgentInfo;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.domain.AgentToken;

import java.util.List;
import java.util.Optional;

/**
 * Agent 注册表（PostgreSQL 抽象）。
 * 负责 Agent 元数据持久化、令牌签发/鉴权与配置下发（Req 1.4–1.7）。
 * 抽象接缝：内存实现为默认兜底，JPA 实现（dlp-center 合并运行时）覆盖。
 */
public interface AgentRegistry {

    /** 注册 Agent：校验必填元数据、持久化、签发有效期 ≤24h 的令牌（Req 1.5/1.6）。 */
    AgentToken register(String tenantId, AgentInfo info);

    /** 鉴权令牌：有效且未过期返回令牌，否则抛 AuthException（Req 1.4）。 */
    AgentToken authenticate(String token);

    /** 心跳：返回该 Agent 当前采集/策略配置及配置版本（Req 1.7）。Agent 不存在抛 NotFoundException。 */
    AgentConfig heartbeat(String agentId);

    /** 列出某租户下全部 Agent（供 DLP Agent 管理页/接入组织 boundTerminals/dlp-center 扫描 targeting）。 */
    List<AgentSummary> list(String tenantId);

    /** 按 agentId 查单个 Agent 摘要。 */
    Optional<AgentSummary> findById(String agentId);
}
