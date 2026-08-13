package com.dlp.platform.gateway.forward;

import java.util.List;
import java.util.Map;

/**
 * 兜底转发器（不再自动注册为 bean）。生产环境由 {@link RestClientForwarder} 真实转发；
 * 测试中可按需 new 或用 @MockBean 替换 Forwarder。
 */
public class NoopForwarder implements Forwarder {

    @Override
    public ForwardResponse forward(ForwardRequest request) {
        return new ForwardResponse(503, ("后端服务未配置：" + request.serviceName()).getBytes(),
                Map.of("Content-Type", List.of("text/plain")));
    }
}
