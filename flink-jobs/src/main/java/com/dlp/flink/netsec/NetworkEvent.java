package com.dlp.flink.netsec;

/**
 * 网络连接事件（从 {@link com.dlp.platform.common.model.TelemetryEvent} NETWORK 通道 payload 抽取）。
 *
 * <p>POJO（公开字段 + getter/setter）以兼容 Flink POJO 序列化与 CEP 算子。
 * 字段对应源码 {@code NetConnInfo}/{@code ActiveLocPort}/{@code ActiveRemAddr} 的公共子集。
 */
public class NetworkEvent implements java.io.Serializable {

    public String tenantId;
    public String eventId;
    public String assetId;
    public String srcIp;
    public String dstIp;
    public int dstPort;
    public int srcPort;
    public String protocol;
    public long timestamp;

    public NetworkEvent() {
    }

    public NetworkEvent(String tenantId, String eventId, String assetId, String srcIp, String dstIp,
                        int dstPort, int srcPort, String protocol, long timestamp) {
        this.tenantId = tenantId;
        this.eventId = eventId;
        this.assetId = assetId;
        this.srcIp = srcIp;
        this.dstIp = dstIp;
        this.dstPort = dstPort;
        this.srcPort = srcPort;
        this.protocol = protocol;
        this.timestamp = timestamp;
    }

    public String getTenantId() { return tenantId; }
    public String getEventId() { return eventId; }
    public String getAssetId() { return assetId; }
    public String getSrcIp() { return srcIp; }
    public String getDstIp() { return dstIp; }
    public int getDstPort() { return dstPort; }
    public int getSrcPort() { return srcPort; }
    public String getProtocol() { return protocol; }
    public long getTimestamp() { return timestamp; }

    public void setTenantId(String v) { this.tenantId = v; }
    public void setEventId(String v) { this.eventId = v; }
    public void setAssetId(String v) { this.assetId = v; }
    public void setSrcIp(String v) { this.srcIp = v; }
    public void setDstIp(String v) { this.dstIp = v; }
    public void setDstPort(int v) { this.dstPort = v; }
    public void setSrcPort(int v) { this.srcPort = v; }
    public void setProtocol(String v) { this.protocol = v; }
    public void setTimestamp(long v) { this.timestamp = v; }
}
