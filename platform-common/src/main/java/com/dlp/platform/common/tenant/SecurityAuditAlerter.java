package com.dlp.platform.common.tenant;

/**
 * 安全审计告警器。检测到越权访问等安全事件时调用，1 秒内生成审计告警记录（Req 13.2）。
 * 抽象接缝：内存实现记录到列表，真实实现可写 WORM 审计存储/发 Kafka。
 */
public interface SecurityAuditAlerter {

    /** 越权访问告警。 */
    void alertCrossTenantAccess(String contextTenantId, String targetTenantId, String requestId, String reason);

    /** 持久化失败告警（Req 14.4：耗尽重试后触发）。 */
    void alertPersistenceFailure(String tenantId, String entityId, String reason);

    /** 读取已记录告警数（供测试/监控）。 */
    long count();
}
