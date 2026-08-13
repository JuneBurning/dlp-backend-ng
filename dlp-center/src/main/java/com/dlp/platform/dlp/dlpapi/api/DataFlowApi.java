package com.dlp.platform.dlp.dlpapi.api;

import java.util.List;

/**
 * DLP 数据流 DTO（对接 apps/web-antd/src/api/dlp/data-flow.ts）。
 * 数据流/血缘/风险路径 = GraphStore（图数据库抽象，design.md §3.4/§4.5）。
 */
public final class DataFlowApi {

    private DataFlowApi() {
    }

    public record OverviewStats(
            long totalFlow, long outboundFlow, long blockedFlow, long highRiskPaths,
            double totalFlowTrend, double outboundFlowTrend, double blockedFlowTrend, double highRiskPathsTrend
    ) {
    }

    public record SankeyNode(String id, String name, String type, String riskLevel) {
    }

    public record SankeyLink(String source, String target, long value, long blockedCount) {
    }

    public record ChannelStat(String channel, long eventCount, double sizeMb, long userCount, long blockedCount) {
    }

    public record FileTraceEvent(String time, String action, String user, String device, String channel, String result) {
    }

    public record FileTraceItem(String id, String fileName, String fileHash, String fileSize,
                                String sensitivity, String owner, String department,
                                List<FileTraceEvent> events) {
    }

    public record RiskPathNode(String id, String name, int category, String riskLevel, int symbolSize) {
    }

    public record RiskPathLink(String source, String target, long value, String label) {
    }

    public record RiskPathCategory(String name) {
    }

    public record SankeyResponse(List<SankeyNode> nodes, List<SankeyLink> links) {
    }

    public record ChannelsResponse(List<ChannelStat> channels) {
    }

    public record RiskPathsResponse(List<RiskPathNode> nodes, List<RiskPathLink> links, List<RiskPathCategory> categories) {
    }

    public record FileTraceResponse(List<FileTraceItem> items, long total) {
    }
}
