package com.dlp.platform.common.storage;

import java.time.Instant;
import java.util.List;

/**
 * 死信队列接缝（Req 14.3/14.4）。
 * 抽象接缝：内存实现为默认兜底，真实实现对接 Kafka DLQ Topic。
 */
public interface DlqStore {

    /** 入队一条死信。 */
    void enqueue(DlqEntry entry);

    /** 返回已到重试时间点的条目（attempts 未达上限）。 */
    List<DlqEntry> dueNow(Instant now);

    /** 更新条目（重试后增加 attempts、设置下次重试时间）。 */
    void update(DlqEntry entry);

    /** 重试成功后移除条目。 */
    void remove(String id);

    /** 标记为最终失败（保留在 DLQ 不丢弃）。 */
    void markExhausted(DlqEntry entry);

    /** 全部条目（供测试/监控）。 */
    List<DlqEntry> all();

    /** 条目总数。 */
    long count();

    /** 已耗尽重试（最终失败）的条目数。 */
    long exhaustedCount();
}
