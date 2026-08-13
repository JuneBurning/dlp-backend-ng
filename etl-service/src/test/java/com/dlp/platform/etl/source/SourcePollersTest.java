package com.dlp.platform.etl.source;

import com.dlp.platform.etl.repository.SourceConfigStore.SourceConfig;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * FilePoller / SyslogPoller v1 stub 测试：supports + 返空 batch。
 */
class SourcePollersTest {

    private final SourceConfig cfg = new SourceConfig("t1", "FILE", true, 30000L, Map.of());

    @Test
    void filePollerSupportsFileTypeAndReturnsEmpty() {
        FilePoller p = new FilePoller();
        assertThat(p.supports("FILE")).isTrue();
        assertThat(p.supports("file")).isTrue();
        assertThat(p.supports("SYSLOG")).isFalse();
        assertThat(p.supports("HTTP")).isFalse();
        assertThat(p.poll(cfg)).isEmpty();
    }

    @Test
    void syslogPollerSupportsSyslogTypeAndReturnsEmpty() {
        SyslogPoller p = new SyslogPoller();
        assertThat(p.supports("SYSLOG")).isTrue();
        assertThat(p.supports("FILE")).isFalse();
        assertThat(p.poll(cfg)).isEmpty();
    }
}
