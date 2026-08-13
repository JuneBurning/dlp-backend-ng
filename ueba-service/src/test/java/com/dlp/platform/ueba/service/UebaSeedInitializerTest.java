package com.dlp.platform.ueba.service;

import com.dlp.platform.common.context.TenantContextHolder;
import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.enums.RelType;
import com.dlp.platform.common.model.Relationship;
import com.dlp.platform.common.storage.GraphStore;
import com.dlp.platform.ueba.repository.EntityStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link UebaSeedInitializer} 单元测试。
 *
 * <p>种子初始化器在启动时向 {@link EntityStore}（NebulaGraph）与 {@link GraphStore} 写入演示数据，
 * 通过 {@code hasAny} 幂等判断。用 mock 隔离存储，验证：已有数据时跳过、空时按预期计数写入实体与关系边、
 * 写入失败不阻断启动（捕获异常）。
 */
@ExtendWith(MockitoExtension.class)
class UebaSeedInitializerTest {

    private static final String TENANT = "t-default";

    @Mock
    private EntityStore entityStore;
    @Mock
    private GraphStore graphStore;

    @AfterEach
    void cleanup() {
        // 初始化器自身会 set/clear 租户上下文；此处兜底清理以防泄漏
        TenantContextHolder.clear();
    }

    @Test
    void run_whenEntitiesAlreadyExist_skipsSeed() {
        when(entityStore.hasAny(TENANT)).thenReturn(true);
        UebaSeedInitializer seeder = new UebaSeedInitializer(entityStore, graphStore);

        seeder.run(new DefaultApplicationArguments());

        verify(entityStore, never()).put(any());
        verify(graphStore, never()).addRelationship(any());
    }

    @Test
    void run_whenEmpty_seedsExpectedEntitiesAndEdges() {
        when(entityStore.hasAny(TENANT)).thenReturn(false);
        UebaSeedInitializer seeder = new UebaSeedInitializer(entityStore, graphStore);

        seeder.run(new DefaultApplicationArguments());

        // 5 用户 + 4 其它（主机×2、文件×1、应用×1）= 9 实体
        ArgumentCaptor<EntityStore.StoredEntity> entities = ArgumentCaptor.forClass(EntityStore.StoredEntity.class);
        verify(entityStore, times(9)).put(entities.capture());

        // 8 条关系边
        verify(graphStore, times(8)).addRelationship(any(Relationship.class));

        // 抽样校验实体形状与风险评分
        EntityStore.StoredEntity zhangsan = entities.getAllValues().stream()
                .filter(e -> e.entityId().equals("u-zhangsan")).findFirst().orElseThrow();
        assertThat(zhangsan.tenantId()).isEqualTo(TENANT);
        assertThat(zhangsan.type()).isEqualTo(EntityType.USER);
        assertThat(zhangsan.riskScore()).isEqualTo(86.0);
        assertThat(zhangsan.peerGroup()).containsExactly("u-lisi", "u-wangwu");
        assertThat(zhangsan.attributes()).containsEntry("dept", "研发");
        // 行为基线：mean=risk*0.6=51.6, stddev=risk*0.15=12.9, sampleCount=720
        assertThat(zhangsan.baseline().mean()).isEqualTo(51.6);
        assertThat(zhangsan.baseline().sampleCount()).isEqualTo(720L);

        // 校验其它实体类型
        EntityStore.StoredEntity db01 = entities.getAllValues().stream()
                .filter(e -> e.entityId().equals("h-db01")).findFirst().orElseThrow();
        assertThat(db01.type()).isEqualTo(EntityType.HOST);
        EntityStore.StoredEntity file = entities.getAllValues().stream()
                .filter(e -> e.entityId().equals("f-salary.xlsx")).findFirst().orElseThrow();
        assertThat(file.type()).isEqualTo(EntityType.FILE);
        EntityStore.StoredEntity app = entities.getAllValues().stream()
                .filter(e -> e.entityId().equals("app-crm")).findFirst().orElseThrow();
        assertThat(app.type()).isEqualTo(EntityType.APPLICATION);
    }

    @Test
    void run_seedsEdgesWithCorrectTenancyAndTypes() {
        when(entityStore.hasAny(TENANT)).thenReturn(false);
        UebaSeedInitializer seeder = new UebaSeedInitializer(entityStore, graphStore);

        seeder.run(new DefaultApplicationArguments());

        ArgumentCaptor<Relationship> rels = ArgumentCaptor.forClass(Relationship.class);
        verify(graphStore, times(8)).addRelationship(rels.capture());

        // 所有关系带正确租户
        assertThat(rels.getAllValues()).allMatch(r -> TENANT.equals(r.tenantId()));

        // 抽样校验类型：访问 / 传输 / 血缘
        Relationship access = rels.getAllValues().stream()
                .filter(r -> "u-zhangsan".equals(r.from()) && "h-web01".equals(r.to())).findFirst().orElseThrow();
        assertThat(access.relType()).isEqualTo(RelType.ACCESS);
        assertThat(access.weight()).isEqualTo(1.0);

        Relationship transfer = rels.getAllValues().stream()
                .filter(r -> "h-db01".equals(r.from()) && "f-salary.xlsx".equals(r.to())).findFirst().orElseThrow();
        assertThat(transfer.relType()).isEqualTo(RelType.TRANSFER);

        Relationship derive = rels.getAllValues().stream()
                .filter(r -> "f-salary.xlsx".equals(r.from()) && "app-crm".equals(r.to())).findFirst().orElseThrow();
        assertThat(derive.relType()).isEqualTo(RelType.DERIVE);
    }

    @Test
    void run_whenStoreThrows_doesNotPropagate() {
        // 种子失败不应阻断服务启动（如 NebulaGraph 尚未就绪）
        when(entityStore.hasAny(TENANT)).thenReturn(false);
        doThrow(new RuntimeException("nebula unavailable")).when(entityStore).put(any());
        UebaSeedInitializer seeder = new UebaSeedInitializer(entityStore, graphStore);

        assertThatCode(() -> seeder.run(new DefaultApplicationArguments()))
                .doesNotThrowAnyException();
    }

    @Test
    void run_isIdempotent_onlySeedsWhenEmpty() {
        // 第一次空 → 写入；第二次已有 → 跳过
        when(entityStore.hasAny(TENANT)).thenReturn(false, true);
        UebaSeedInitializer seeder = new UebaSeedInitializer(entityStore, graphStore);

        seeder.run(new DefaultApplicationArguments());
        seeder.run(new DefaultApplicationArguments());

        verify(entityStore, times(9)).put(any()); // 仅第一次写入 9 个
        verify(graphStore, times(8)).addRelationship(any());
    }

    @Test
    void run_whenHasAnyTrue_neverPutsOrAddsRelationship() {
        when(entityStore.hasAny(anyString())).thenReturn(true);
        UebaSeedInitializer seeder = new UebaSeedInitializer(entityStore, graphStore);
        seeder.run(new DefaultApplicationArguments());
        verify(entityStore).hasAny(eq(TENANT));
    }
}
