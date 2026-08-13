package com.dlp.flink.netsec;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PortScanAndDDosConditionTest {

    @Test
    void portScanWhitelistExcludesKnownIps() {
        PortScanCondition cond = new PortScanCondition(Set.of("10.0.0.1"));
        assertThat(cond.filter(event("10.0.0.1"))).isFalse();
        assertThat(cond.filter(event("203.0.113.42"))).isTrue();
        assertThat(cond.filter(null)).isFalse();
    }

    @Test
    void ddosSkipsWhitelistedBusinessPorts() {
        DDosCondition cond = new DDosCondition(Set.of(80, 443));
        assertThat(cond.filter(event(80))).isFalse();
        assertThat(cond.filter(event(3306))).isTrue();
    }

    private static NetworkEvent event(String srcIp) {
        return new NetworkEvent("t1", "ev1", "asset1", srcIp, "10.0.0.2",
                54321, 12345, "tcp", System.currentTimeMillis());
    }

    private static NetworkEvent event(int dstPort) {
        return new NetworkEvent("t1", "ev1", "asset1", "10.0.0.1", "10.0.0.2",
                dstPort, 12345, "tcp", System.currentTimeMillis());
    }
}
