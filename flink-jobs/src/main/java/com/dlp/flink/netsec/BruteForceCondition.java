package com.dlp.flink.netsec;

import org.apache.flink.cep.pattern.conditions.SimpleCondition;

import java.util.Set;

/**
 * 暴力破解条件（移植自 secbrain {@code BruteForceCondition.filter}）。
 *
 * <p>源码语义：本地端口 ∈ 黑名单端口集。源码还要求 remoteAddrList.size ≥ minCount（聚合后判定）；
 * 此处在 CEP {@code Pattern.times(minCount)} 中实现阈值计数，本条件只做端口黑名单过滤。
 */
public class BruteForceCondition extends SimpleCondition<NetworkEvent> {

    private final Set<Integer> portBlacklist;

    public BruteForceCondition(Set<Integer> portBlacklist) {
        this.portBlacklist = portBlacklist;
    }

    @Override
    public boolean filter(NetworkEvent event) {
        return portBlacklist.contains(event.dstPort);
    }
}
