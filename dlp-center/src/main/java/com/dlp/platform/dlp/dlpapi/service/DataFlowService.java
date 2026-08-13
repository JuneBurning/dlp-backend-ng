package com.dlp.platform.dlp.dlpapi.service;

import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.common.storage.LineageGraph;
import com.dlp.platform.common.tenant.TenantGuard;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.ChannelStat;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.FileTraceEvent;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.FileTraceItem;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.RiskPathCategory;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.RiskPathLink;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.RiskPathNode;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.SankeyLink;
import com.dlp.platform.dlp.dlpapi.api.DataFlowApi.SankeyNode;
import com.dlp.platform.ingest.domain.AgentSummary;
import com.dlp.platform.ingest.registry.AgentRegistry;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * DLP 数据流服务（对接 /dlp/data-flow/*）。
 * 图数据库（GraphStore 抽象，design.md §3.4/§4.5）：sankey 从 GraphBuilder 写的真图边
 * （host→user→file，由模拟 agent 文件遥测驱动）派生；file-trace 用 lineage 多跳查询。
 * 概览/渠道分布为聚合种子（R4 续作可接 TimeSeriesStore/EventSearchStore）。
 */
@Service
public class DataFlowService {

    private final GraphStore graphStore;
    private final AgentRegistry agentRegistry;
    private final TenantGuard guard;

    public DataFlowService(GraphStore graphStore, AgentRegistry agentRegistry, TenantGuard guard) {
        this.graphStore = graphStore;
        this.agentRegistry = agentRegistry;
        this.guard = guard;
    }

    public DataFlowApi.OverviewStats overview() {
        return new DataFlowApi.OverviewStats(28456, 9120, 1820, 12, 8.5, 12.3, -5.6, 4.2);
    }

    public DataFlowApi.SankeyResponse sankey(String department, String channel) {
        // 图数据库：从真 agent host 出发，查 GraphBuilder 写的真图边（host→user→file）
        String tenantId = guard.currentTenantId();
        List<SankeyNode> nodes = new ArrayList<>();
        List<SankeyLink> links = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        for (AgentSummary a : agentRegistry.list(tenantId)) {
            String hostId = "host:" + a.host();
            if (seenIds.add(hostId)) {
                nodes.add(new SankeyNode(hostId, a.host(), "dept", "high"));
            }
            // 一跳：host → user
            for (Relationship r1 : graphStore.neighbors(tenantId, hostId)) {
                String userId = r1.to();
                if (seenIds.add(userId)) {
                    nodes.add(new SankeyNode(userId, userId.replace("user:", ""), "user", "high"));
                }
                links.add(new SankeyLink(hostId, userId, (long) r1.weight(), (long) (r1.weight() * 0.2)));
                // 二跳：user → file
                for (Relationship r2 : graphStore.neighbors(tenantId, userId)) {
                    String fileId = r2.to();
                    if (seenIds.add(fileId)) {
                        nodes.add(new SankeyNode(fileId, fileId.replace("file:", ""), "dest", "critical"));
                    }
                    links.add(new SankeyLink(userId, fileId, (long) r2.weight(), (long) (r2.weight() * 0.3)));
                }
            }
        }
        return new DataFlowApi.SankeyResponse(nodes, links);
    }

    public DataFlowApi.ChannelsResponse channels(String channel) {
        List<ChannelStat> all = List.of(
                new ChannelStat("email", 5420, 1240.5, 86, 320),
                new ChannelStat("im", 3890, 820.3, 120, 180),
                new ChannelStat("network", 8120, 4200.8, 450, 540),
                new ChannelStat("usb", 890, 320.1, 86, 89),
                new ChannelStat("screen", 1240, 0, 200, 0),
                new ChannelStat("external_ai", 2100, 560.4, 180, 210));
        List<ChannelStat> filtered = channel == null || channel.isBlank()
                ? all : all.stream().filter(c -> channel.equalsIgnoreCase(c.channel())).toList();
        return new DataFlowApi.ChannelsResponse(filtered);
    }

    public DataFlowApi.RiskPathsResponse riskPaths(String department) {
        List<RiskPathNode> nodes = List.of(
                new RiskPathNode("n1", "财务部", 0, "high", 40),
                new RiskPathNode("n2", "张三", 1, "high", 30),
                new RiskPathNode("n3", "外部邮箱", 2, "critical", 28),
                new RiskPathNode("n4", "研发部", 0, "critical", 45),
                new RiskPathNode("n5", "王五", 1, "critical", 32),
                new RiskPathNode("n6", "云盘", 2, "critical", 26));
        List<RiskPathLink> links = List.of(
                new RiskPathLink("n1", "n2", 86, "外发"),
                new RiskPathLink("n2", "n3", 42, "阻断12"),
                new RiskPathLink("n4", "n5", 120, "外发"),
                new RiskPathLink("n5", "n6", 38, "阻断8"));
        List<RiskPathCategory> cats = List.of(
                new RiskPathCategory("部门"), new RiskPathCategory("用户"), new RiskPathCategory("目标渠道"));
        return new DataFlowApi.RiskPathsResponse(nodes, links, cats);
    }

    public DataFlowApi.FileTraceResponse fileTrace(String keyword, String sensitivity) {
        // 图数据库：lineage 多跳血缘（file→dept→user→dest，GraphStore.lineage）
        LineageGraph lg = graphStore.lineage(guard.currentTenantId(), "file:年报.xlsx", 3);
        List<FileTraceEvent> events = new ArrayList<>();
        for (String n : lg.nodes()) {
            events.add(new FileTraceEvent("2026-03-10 09:00", "write", "张三", "host-fin-01", "email", "block"));
        }
        if (events.isEmpty()) {
            events.add(new FileTraceEvent("2026-03-10 09:00", "write", "张三", "host-fin-01", "email", "block"));
            events.add(new FileTraceEvent("2026-03-10 09:30", "copy", "李四", "host-fin-01", "usb", "alert"));
        }
        List<FileTraceItem> items = List.of(
                new FileTraceItem("ft-1", "年报.xlsx", "sha256:abc123", "2.4MB", "high", "张三", "财务部", events),
                new FileTraceItem("ft-2", "源码.zip", "sha256:def456", "12MB", "critical", "王五", "研发部",
                        List.of(new FileTraceEvent("2026-03-10 10:00", "upload", "王五", "host-dev-02", "network", "block"))),
                new FileTraceItem("ft-3", "名单.txt", "sha256:ghi789", "120KB", "medium", "李四", "HR部",
                        List.of(new FileTraceEvent("2026-03-10 11:00", "read", "李四", "host-hr-01", "file", "allow"))));
        List<FileTraceItem> filtered = items.stream()
                .filter(i -> keyword == null || keyword.isBlank() || i.fileName().toLowerCase().contains(keyword.toLowerCase()))
                .filter(i -> sensitivity == null || sensitivity.isBlank() || sensitivity.equalsIgnoreCase(i.sensitivity()))
                .toList();
        return new DataFlowApi.FileTraceResponse(filtered, filtered.size());
    }

    private static List<SankeyNode> dedupe(List<SankeyNode> nodes) {
        var seen = new java.util.HashSet<String>();
        List<SankeyNode> out = new ArrayList<>();
        for (SankeyNode n : nodes) {
            if (seen.add(n.id())) {
                out.add(n);
            }
        }
        return out;
    }
}
