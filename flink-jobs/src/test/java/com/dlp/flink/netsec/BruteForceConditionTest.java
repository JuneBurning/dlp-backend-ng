package com.dlp.flink.netsec;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class BruteForceConditionTest {

    private final BruteForceCondition cond = new BruteForceCondition(Set.of(22, 3306, 3389));

    @Test
    void matchesBlacklistedPort() {
        assertThat(cond.filter(event(22))).isTrue();
        assertThat(cond.filter(event(3306))).isTrue();
    }

    @Test
    void rejectsNonBlacklistedPort() {
        assertThat(cond.filter(event(80))).isFalse();
        assertThat(cond.filter(event(443))).isFalse();
    }

    private static NetworkEvent event(int dstPort) {
        return new NetworkEvent("t1", "ev1", "asset1", "10.0.0.1", "10.0.0.2",
                dstPort, 54321, "tcp", System.currentTimeMillis());
    }
}
