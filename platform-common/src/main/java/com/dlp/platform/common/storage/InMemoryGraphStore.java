package com.dlp.platform.common.storage;

import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.model.Relationship;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 内存版图库。默认兜底实现（无 NebulaGraph 环境与测试用）。
 * 血缘查询：从根资产 BFS 沿 relType=derive 边扩展，最多 maxDepth 层。
 */
public class InMemoryGraphStore implements GraphStore {

    private final List<Relationship> relationships = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<String, List<Relationship>> byTenant = new ConcurrentHashMap<>();

    @Override
    public void addRelationship(Relationship rel) {
        TenantIdValidator.requireNonBlank(rel.tenantId());
        relationships.add(rel);
        byTenant.computeIfAbsent(rel.tenantId(), t -> new CopyOnWriteArrayList<>()).add(rel);
    }

    @Override
    public LineageGraph lineage(String tenantId, String assetId, int maxDepth) {
        List<Relationship> tenantRels = byTenant.getOrDefault(tenantId, List.of());
        Set<String> nodes = new HashSet<>();
        nodes.add(assetId);
        List<Relationship> edges = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        visited.add(assetId);
        LinkedList<String> frontier = new LinkedList<>();
        frontier.add(assetId);
        int depth = 0;
        boolean truncated = false;
        while (!frontier.isEmpty() && depth < maxDepth) {
            int levelSize = frontier.size();
            boolean addedAtThisLevel = false;
            for (int i = 0; i < levelSize; i++) {
                String current = frontier.poll();
                for (Relationship rel : tenantRels) {
                    if (rel.relType() != RelType.DERIVE) {
                        continue;
                    }
                    if (rel.from().equals(current) && !visited.contains(rel.to())) {
                        visited.add(rel.to());
                        nodes.add(rel.to());
                        edges.add(rel);
                        frontier.add(rel.to());
                        addedAtThisLevel = true;
                    }
                }
            }
            if (!addedAtThisLevel) {
                break;
            }
            depth++;
        }
        if (!frontier.isEmpty()) {
            // 仍有未展开节点 → 因 maxDepth 截断
            truncated = true;
        }
        return new LineageGraph(assetId, new ArrayList<>(nodes), edges, depth, truncated);
    }

    public long count() {
        return relationships.size();
    }

    @Override
    public List<Relationship> neighbors(String tenantId, String entityId) {
        List<Relationship> tenantRels = byTenant.getOrDefault(tenantId, List.of());
        return tenantRels.stream()
                .filter(r -> r.from().equals(entityId) || r.to().equals(entityId))
                .toList();
    }

    public void clear() {
        relationships.clear();
        byTenant.clear();
    }
}
