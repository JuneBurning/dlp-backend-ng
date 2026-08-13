package com.dlp.platform.common.storage;

/**
 * 事件总线 Topic 常量（单一事实源，避免各模块字面量重复导致不一致）。
 */
public final class Topics {

    /** 原始遥测事件分通道 Topic 前缀（ingest 写入，stream 消费）。 */
    public static final String RAW_EVENTS_PREFIX = "raw-events-";

    /** 策略更新 Topic（policy 发布，stream 订阅热加载，Req 2.6）。 */
    public static final String POLICY_UPDATES = "policy-updates";

    /** 告警事件 Topic（stream 输出检测告警，xdr/soar 消费）。 */
    public static final String ALERT_EVENTS = "alert-events";

    /** playbook 触发 Topic（告警→SOAR 自动触发 playbook，Task 24.2）。 */
    public static final String PLAYBOOK_TRIGGERS = "playbook-triggers";

    /** 信任事件 Topic（zero-trust 评估/执行产出，供 UEBA/SOAR/审计消费，Req 7.x）。 */
    public static final String TRUST_EVENTS = "trust-events";

    /** UEBA 基线 Topic（flink-jobs 在线基线计算产出，ueba-service 消费落库，design.md:220）。 */
    public static final String UEBA_BASELINES = "ueba-baselines";

    /** UEBA 同类群体偏离 Topic（flink-jobs 群体基线产出，ueba-service 消费落库，design.md §3.6）。 */
    public static final String UEBA_PEER_DEVIATIONS = "ueba-peer-deviations";

    /** UEBA 在线风险评分 Topic（flink-jobs 滚动风险引擎产出，ueba-service 消费更新实体风险分，design.md §3.6）。 */
    public static final String UEBA_RISK_SCORES = "ueba-risk-scores";

    /** 外部数据源 ETL 请求/回放通道（etl-service 事件驱动入口）。 */
    public static final String EXTERNAL_EVENTS = "external-events";

    private Topics() {
    }

    /** 构造某通道的 raw-events Topic 名。 */
    public static String rawEvents(String channelCode) {
        return RAW_EVENTS_PREFIX + channelCode;
    }
}
