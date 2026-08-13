package com.dlp.flink.netsec;

import org.apache.flink.cep.pattern.conditions.SimpleCondition;

import java.util.Set;

/**
 * 端口扫描条件（移植自 secbrain {@code PortScanCondition.filter}）。
 *
 * <p>源码语义：portSet.size ≥ minCount && remIp ∉ 白名单（聚合后判定）。
 * 此处条件做源 IP 白名单过滤；阈值与"扫到的端口数"由 CEP {@code times(minCount)} 计数代理。
 */
public class PortScanCondition extends SimpleCondition<NetworkEvent> {

    private final Set<String> ipWhitelist;

    public PortScanCondition(Set<String> ipWhitelist) {
        this.ipWhitelist = ipWhitelist;
    }

    @Override
    public boolean filter(NetworkEvent event) {
        return event != null && event.srcIp != null && !ipWhitelist.contains(event.srcIp);
    }
}
