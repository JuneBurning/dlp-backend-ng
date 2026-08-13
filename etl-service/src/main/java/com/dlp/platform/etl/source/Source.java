package com.dlp.platform.etl.source;

/**
 * 数据源抽象（借签 secbrain data-etl {@code Source}）。
 * 流式/轮询源实现此接口；HTTP push 不走 Source，由 {@code EtlController} 直接调 {@code EtlHandler}。
 * <p>统一 push 模型：所有源将原始报文 push 进 {@code EtlHandler.ingest(raw, sourceType, tenantId)}。
 */
public interface Source {

    /** 源类型标识（EVENTBUS / FILE / SYSLOG / KAFKA ...）。 */
    String type();

    /** 启动源（订阅 / 打开文件 / 注册轮询）。 */
    void start();

    /** 停止源（teardown）。 */
    void stop();
}
