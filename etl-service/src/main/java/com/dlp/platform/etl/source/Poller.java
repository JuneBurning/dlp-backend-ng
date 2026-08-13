package com.dlp.platform.etl.source;

import com.dlp.platform.etl.repository.SourceConfigStore.SourceConfig;

import java.util.List;

/**
 * 轮询策略（v1 stub）：按源类型从外部系统拉取一批原始报文。
 * 由 {@code EtlScheduler} 在调度周期内遍历租户源配置时调用。
 * v1 实现 {@link FilePoller} / {@link SyslogPoller} 返回空（占位，标 TODO v2）。
 */
public interface Poller {

    /** 是否处理该源类型。 */
    boolean supports(String sourceType);

    /** 拉取一批原始报文（可能为空）。 */
    List<String> poll(SourceConfig config);
}
