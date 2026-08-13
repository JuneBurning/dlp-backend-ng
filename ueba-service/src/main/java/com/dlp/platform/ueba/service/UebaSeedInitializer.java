package com.dlp.platform.ueba.service;

import com.dlp.platform.common.context.TenantContext;
import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.model.Entity;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.ueba.repository.EntityStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * UEBA 演示种子数据：启动时若默认租户无实体，则向 NebulaGraph 写入一批实体画像与关系，
 * 供前端 entity-master / entity-detail / peer-group / relationship-graph 页面展示真实数据。
 * 通过 dlp.ueba.seed.enabled=true 开启（默认开启）；生产可关闭。
 */
@Component
@ConditionalOnProperty(prefix = "dlp.ueba.seed", name = "enabled", havingValue = "true", matchIfMissing = true)
public class UebaSeedInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UebaSeedInitializer.class);
    private static final String TENANT = "t-default";

    private final EntityStore entityStore;
    private final GraphStore graphStore;

    public UebaSeedInitializer(EntityStore entityStore, GraphStore graphStore) {
        this.entityStore = entityStore;
        this.graphStore = graphStore;
    }

    @Override
    public void run(ApplicationArguments args) {
        // 种子写入需要租户上下文（NebulaGraphStore/NebulaEntityStore 校验 tenantId）。
        TenantContextHolder.set(new TenantContext(TENANT, UUID.randomUUID().toString()));
        try {
            if (entityStore.hasAny(TENANT)) {
                log.info("UEBA 已存在实体数据，跳过种子写入");
                return;
            }
            seed();
            log.info("UEBA 种子数据写入完成（租户 {}）", TENANT);
        } catch (Exception e) {
            // 种子失败不应阻断服务启动（如 NebulaGraph 尚未就绪时）。
            log.warn("UEBA 种子数据写入失败（可稍后手动触发）：{}", e.getMessage());
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void seed() {
        // 用户实体（含风险与同类群组）
        putUser("u-zhangsan", 86, List.of("u-lisi", "u-wangwu"), Map.of("dept", "研发", "title", "高级工程师"));
        putUser("u-lisi", 42, List.of("u-zhangsan", "u-wangwu"), Map.of("dept", "研发", "title", "工程师"));
        putUser("u-wangwu", 71, List.of("u-zhangsan", "u-lisi"), Map.of("dept", "研发", "title", "工程师"));
        putUser("u-zhaoliu", 33, List.of("u-sunqi"), Map.of("dept", "财务", "title", "会计"));
        putUser("u-sunqi", 95, List.of("u-zhaoliu"), Map.of("dept", "财务", "title", "财务主管"));

        // 主机 / 文件 / 应用实体
        put("h-web01", EntityType.HOST, 55, List.of(), Map.of("os", "Linux", "zone", "dmz"));
        put("h-db01", EntityType.HOST, 78, List.of(), Map.of("os", "Linux", "zone", "internal"));
        put("f-salary.xlsx", EntityType.FILE, 88, List.of(), Map.of("class", "机密", "owner", "u-sunqi"));
        put("app-crm", EntityType.APPLICATION, 40, List.of(), Map.of("vendor", "internal"));

        // 关系边：访问 / 传输 / 血缘
        edge("u-zhangsan", "h-web01", RelType.ACCESS, 1.0);
        edge("u-zhangsan", "h-db01", RelType.ACCESS, 0.8);
        edge("h-db01", "f-salary.xlsx", RelType.TRANSFER, 0.9);
        edge("u-sunqi", "f-salary.xlsx", RelType.ACCESS, 1.0);
        edge("u-wangwu", "app-crm", RelType.ACCESS, 0.6);
        edge("u-lisi", "app-crm", RelType.ACCESS, 0.5);
        // 数据血缘（derive）：源文件派生下游
        edge("f-salary.xlsx", "app-crm", RelType.DERIVE, 1.0);
        edge("app-crm", "h-web01", RelType.DERIVE, 0.7);
    }

    private void putUser(String id, double risk, List<String> peers, Map<String, Object> attrs) {
        put(id, EntityType.USER, risk, peers, attrs);
    }

    private void put(String id, EntityType type, double risk, List<String> peers, Map<String, Object> attrs) {
        entityStore.put(new EntityStore.StoredEntity(id, TENANT, type, attrs, risk,
                new Entity.BehaviorBaseline(risk * 0.6, risk * 0.15, 720), peers));
    }

    private void edge(String from, String to, RelType type, double weight) {
        graphStore.addRelationship(new Relationship(from, to, TENANT, type, weight, Instant.now()));
    }
}
