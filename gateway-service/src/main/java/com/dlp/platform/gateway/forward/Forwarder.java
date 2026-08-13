package com.dlp.platform.gateway.forward;

/**
 * 转发器接缝（Task 24.1）。默认 NoopForwarder 返回 503（后端未配置）；
 * 生产用 RestClient/HTTP 客户端实现，测试用 MockBean 替换。
 */
public interface Forwarder {
    ForwardResponse forward(ForwardRequest request);
}
