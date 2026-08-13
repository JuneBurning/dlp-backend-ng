package com.dlp.platform.etl.repository;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingDeque;

/**
 * 内存版运行历史存储（默认兜底，有界队列留最近 N 条）。
 * 激活：{@code dlp.etl.run-store=inmem}（缺省）。
 * <p>仅靠 {@code @ConditionalOnProperty}（inmem 与 jpa 互斥），不使用 {@code @ConditionalOnMissingBean}
 * ——后者在组件扫描的 @Component 上会自引用自身导致 bean 被跳过。
 */
@Component
@ConditionalOnProperty(prefix = "dlp.etl", name = "run-store", havingValue = "inmem", matchIfMissing = true)
public class InMemoryEtlRunStore implements EtlRunStore {

    private static final int CAPACITY = 10_000;
    private final LinkedBlockingDeque<EtlRun> runs = new LinkedBlockingDeque<>(CAPACITY);

    @Override
    public void save(EtlRun run) {
        while (!runs.offerLast(run)) {
            runs.pollFirst(); // 满则淘汰最旧
        }
    }

    @Override
    public Map<String, Object> forTenant(String tenantId, Integer page, Integer pageSize) {
        List<EtlRun> items = runs.stream()
                .filter(r -> r.tenantId().equals(tenantId))
                .toList();
        return paginate(items, page, pageSize);
    }

    @Override
    public Map<String, Object> stats() {
        long total = runs.size();
        long ok = runs.stream().filter(r -> "OK".equals(r.status())).count();
        long dirty = runs.stream().filter(r -> "DIRTY".equals(r.status())).count();
        long fail = runs.stream().filter(r -> "FAIL".equals(r.status())).count();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("total", total);
        m.put("ok", ok);
        m.put("dirty", dirty);
        m.put("fail", fail);
        return m;
    }

    static Map<String, Object> paginate(List<EtlRun> items, Integer page, Integer pageSize) {
        int p = page == null || page < 1 ? 1 : page;
        int size = pageSize == null || pageSize < 1 ? 20 : Math.min(pageSize, 100);
        int from = Math.min((p - 1) * size, items.size());
        int to = Math.min(from + size, items.size());
        List<EtlRun> pageItems = items.subList(from, to);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("items", pageItems);
        r.put("total", items.size());
        r.put("page", p);
        r.put("pageSize", size);
        return r;
    }
}
