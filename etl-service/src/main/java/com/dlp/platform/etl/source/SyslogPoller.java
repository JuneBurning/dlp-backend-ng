package com.dlp.platform.etl.source;

import com.dlp.platform.etl.repository.SourceConfigStore.SourceConfig;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Syslog 源轮询器（v1 stub）。v2 TODO：对接 syslog UDP/TCP 监听或轮询。
 */
@Component
public class SyslogPoller implements Poller {

    @Override
    public boolean supports(String sourceType) {
        return "SYSLOG".equalsIgnoreCase(sourceType);
    }

    @Override
    public List<String> poll(SourceConfig config) {
        // TODO v2：syslog 协议接入
        return List.of();
    }
}
