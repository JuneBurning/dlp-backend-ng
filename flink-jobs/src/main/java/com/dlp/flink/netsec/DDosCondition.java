package com.dlp.flink.netsec;

import org.apache.flink.cep.pattern.conditions.SimpleCondition;

import java.util.Set;

/**
 * DDoS 条件（移植自 secbrain {@code DDosCondition.filter}）。
 *
 * <p>源码语义：remoteAddrList.size ≥ minCount && loc_port ∉ 白名单（聚合后判定）。
 * 此处条件做目的端口白名单过滤；阈值由 CEP {@code times(minCount)} 计数。
 */
public class DDosCondition extends SimpleCondition<NetworkEvent> {

    private final Set<Integer> portWhitelist;

    public DDosCondition(Set<Integer> portWhitelist) {
        this.portWhitelist = portWhitelist;
    }

    @Override
    public boolean filter(NetworkEvent event) {
        return !portWhitelist.contains(event.dstPort);
    }
}
