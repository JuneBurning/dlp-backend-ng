package com.dlp.platform.ueba.repository;

import com.dlp.platform.common.enums.EntityType;
import com.dlp.platform.common.model.Entity;
import com.dlp.platform.common.storage.nebula.NebulaGraphException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vesoft.nebula.client.graph.SessionPool;
import com.vesoft.nebula.client.graph.data.ResultSet;
import com.vesoft.nebula.client.graph.data.ValueWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link NebulaEntityStore} 单元测试。
 *
 * <p>用 mock {@link SessionPool}（非 final、可 mock）隔离 NebulaGraph server，验证：
 * nGQL 构造、JSON 序列化/反序列化、租户隔离校验、{@code hasAny}/{@code clear} 语义、
 * 执行失败包装为 {@link NebulaGraphException}。{@link ValueWrapper} 等读取链路通过桩
 * 行为覆盖；真实 Nebula 端到端由 gated 集成测试覆盖。
 */
@ExtendWith(MockitoExtension.class)
class NebulaEntityStoreTest {

    private static final String TENANT = "t1";

    @Mock
    private SessionPool sessionPool;
    private final ObjectMapper mapper = new ObjectMapper();
    private NebulaEntityStore store;

    @BeforeEach
    void setup() {
        store = new NebulaEntityStore(sessionPool, mapper, false); // 关闭 schema 自动初始化
    }

    // ---- 桩辅助 ----

    private ResultSet ok() {
        ResultSet rs = mock(ResultSet.class);
        when(rs.isSucceeded()).thenReturn(true);
        return rs;
    }

    /** 字符串列值。 */
    private ValueWrapper strVal(String s) throws Exception {
        ValueWrapper v = mock(ValueWrapper.class);
        when(v.isNull()).thenReturn(false);
        when(v.isString()).thenReturn(true);
        when(v.asString()).thenReturn(s);
        return v;
    }

    private ValueWrapper doubleVal(double d) throws Exception {
        ValueWrapper v = mock(ValueWrapper.class);
        when(v.isNull()).thenReturn(false);
        when(v.isDouble()).thenReturn(true);
        when(v.asDouble()).thenReturn(d);
        return v;
    }

    private ValueWrapper longVal(long l) throws Exception {
        ValueWrapper v = mock(ValueWrapper.class);
        when(v.isNull()).thenReturn(false);
        when(v.isLong()).thenReturn(true);
        when(v.asLong()).thenReturn(l);
        return v;
    }

    private ResultSet.Record record(Map<String, ValueWrapper> cols) throws Exception {
        ResultSet.Record row = mock(ResultSet.Record.class);
        when(row.get(anyString())).thenAnswer(inv -> cols.get(inv.<String>getArgument(0)));
        return row;
    }

    private EntityStore.StoredEntity sampleEntity() {
        return new EntityStore.StoredEntity("u1", TENANT, EntityType.USER,
                Map.of("dept", "研发"), 86.0,
                new Entity.BehaviorBaseline(51.6, 12.9, 720L),
                List.of("u-lisi", "u-wangwu"));
    }

    // ---- clear ----

    @Test
    void clear_throwsUnsupportedOperation() {
        assertThatThrownBy(() -> store.clear())
                .isInstanceOf(UnsupportedOperationException.class);
        verifyNoInteractions(sessionPool);
    }

    // ---- initSchema ----

    @Test
    void initSchema_whenDisabled_isNoop() {
        // @BeforeEach 已传 autoInitSchema=false；直接调用不应执行任何 nGQL
        store.initSchema();
        verifyNoInteractions(sessionPool);
    }

    @Test
    void initSchema_whenEnabled_executesDdl() throws Exception {
        NebulaEntityStore s = new NebulaEntityStore(sessionPool, mapper, true);
        ResultSet rs = ok();
        when(sessionPool.execute(anyString())).thenReturn(rs);

        s.initSchema();

        ArgumentCaptor<String> ngql = ArgumentCaptor.forClass(String.class);
        verify(sessionPool, org.mockito.Mockito.atLeast(2)).execute(ngql.capture());
        assertThat(ngql.getAllValues()).anyMatch(q -> q.contains("CREATE TAG IF NOT EXISTS ueba_profile"));
        assertThat(ngql.getAllValues()).anyMatch(q -> q.contains("CREATE TAG INDEX IF NOT EXISTS idx_ueba_tenant"));
    }

    // ---- put ----

    @Test
    void put_executesInsertVertexNgqlWithVidAndJson() throws Exception {
        ResultSet rs = ok();
        when(sessionPool.execute(anyString())).thenReturn(rs);

        store.put(sampleEntity());

        ArgumentCaptor<String> ngql = ArgumentCaptor.forClass(String.class);
        verify(sessionPool).execute(ngql.capture());
        String q = ngql.getValue();
        // VID = tenantId:entityId
        assertThat(q).contains("\"t1:u1\"");
        assertThat(q).contains("INSERT VERTEX ueba_profile");
        assertThat(q).contains("ueba_profile");          // tag
        assertThat(q).contains("user");                  // entity_type code
        // peer_group / attributes 以 JSON 字符串嵌入
        assertThat(q).contains("u-lisi");
        assertThat(q).contains("dept");
    }

    @Test
    void put_whenExecuteFails_throwsNebulaGraphException() throws Exception {
        when(sessionPool.execute(anyString())).thenThrow(new RuntimeException("conn refused"));

        assertThatThrownBy(() -> store.put(sampleEntity()))
                .isInstanceOf(NebulaGraphException.class)
                .hasMessageContaining("nGQL 执行异常");
    }

    @Test
    void put_whenResultSetFailed_throwsNebulaGraphException() throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.isSucceeded()).thenReturn(false);
        when(rs.getErrorMessage()).thenReturn("syntax error");
        when(sessionPool.execute(anyString())).thenReturn(rs);

        assertThatThrownBy(() -> store.put(sampleEntity()))
                .isInstanceOf(NebulaGraphException.class)
                .hasMessageContaining("nGQL 执行失败");
    }

    @Test
    void put_nullBaseline_defaultsToZeros() throws Exception {
        ResultSet rs = ok();
        when(sessionPool.execute(anyString())).thenReturn(rs);
        EntityStore.StoredEntity e = new EntityStore.StoredEntity("u2", TENANT, EntityType.HOST,
                Map.of(), 50.0, null, List.of());

        store.put(e); // 不应抛 NPE

        ArgumentCaptor<String> ngql = ArgumentCaptor.forClass(String.class);
        verify(sessionPool).execute(ngql.capture());
        // mean/stddev=0, sampleCount=0
        assertThat(ngql.getValue()).contains("0.000000", "0");
    }

    // ---- hasAny ----

    @Test
    void hasAny_whenNoRows_returnsFalse() throws Exception {
        ResultSet rs = ok();
        when(rs.rowsSize()).thenReturn(0);
        when(sessionPool.execute(anyString())).thenReturn(rs);

        assertThat(store.hasAny(TENANT)).isFalse();
    }

    @Test
    void hasAny_whenRows_returnsTrue() throws Exception {
        ResultSet rs = ok();
        when(rs.rowsSize()).thenReturn(1);
        when(sessionPool.execute(anyString())).thenReturn(rs);

        assertThat(store.hasAny(TENANT)).isTrue();
    }

    @Test
    void hasAny_whenExecuteReturnsNull_returnsFalse() throws Exception {
        when(sessionPool.execute(anyString())).thenReturn(null);
        assertThat(store.hasAny(TENANT)).isFalse();
    }

    // ---- findById ----

    @Test
    void findById_whenNoRows_returnsEmpty() throws Exception {
        ResultSet rs = ok();
        when(rs.rowsSize()).thenReturn(0);
        when(sessionPool.execute(anyString())).thenReturn(rs);

        assertThat(store.findById(TENANT, "u1")).isEmpty();
    }

    @Test
    void findById_whenRowsPresent_returnsEntity() throws Exception {
        EntityStore.StoredEntity src = sampleEntity();
        ResultSet rs = ok();
        when(rs.rowsSize()).thenReturn(1);
        ResultSet.Record row = record(Map.of(
                "tid", strVal(TENANT),
                "eid", strVal("u1"),
                "etype", strVal("user"),
                "score", doubleVal(86.0),
                "mean", doubleVal(51.6),
                "stddev", doubleVal(12.9),
                "sc", longVal(720L),
                "pg", strVal(mapper.writeValueAsString(List.of("u-lisi", "u-wangwu"))),
                "attrs", strVal(mapper.writeValueAsString(Map.of("dept", "研发")))
        ));
        when(rs.rowValues(0)).thenReturn(row);
        when(sessionPool.execute(anyString())).thenReturn(rs);

        Optional<EntityStore.StoredEntity> found = store.findById(TENANT, "u1");

        assertThat(found).isPresent();
        EntityStore.StoredEntity e = found.get();
        assertThat(e.entityId()).isEqualTo("u1");
        assertThat(e.tenantId()).isEqualTo(TENANT);
        assertThat(e.type()).isEqualTo(EntityType.USER);
        assertThat(e.riskScore()).isEqualTo(86.0);
        assertThat(e.baseline()).isEqualTo(new Entity.BehaviorBaseline(51.6, 12.9, 720L));
        assertThat(e.peerGroup()).containsExactly("u-lisi", "u-wangwu");
        assertThat(e.attributes()).containsEntry("dept", "研发");
    }

    @Test
    void findById_whenTenantMismatch_returnsEmpty() throws Exception {
        // VID 前缀已隔离，这里防跨租户读取：row.tenantId 与请求租户不一致 → 空（提前返回，不读其它列）
        ResultSet rs = ok();
        when(rs.rowsSize()).thenReturn(1);
        ResultSet.Record row = record(Map.of(
                "tid", strVal("other-tenant") // 跨租户
        ));
        when(rs.rowValues(0)).thenReturn(row);
        when(sessionPool.execute(anyString())).thenReturn(rs);

        assertThat(store.findById(TENANT, "u1")).isEmpty();
    }

    @Test
    void findById_whenUnknownTypeCode_defaultsToUser() throws Exception {
        ResultSet rs = ok();
        when(rs.rowsSize()).thenReturn(1);
        ResultSet.Record row = record(Map.of(
                "tid", strVal(TENANT),
                "eid", strVal("x1"),
                "etype", strVal("not-a-real-code"),
                "score", doubleVal(5.0),
                "mean", doubleVal(0.0),
                "stddev", doubleVal(0.0),
                "sc", longVal(0L),
                "pg", strVal("[]"),
                "attrs", strVal("{}")
        ));
        when(rs.rowValues(0)).thenReturn(row);
        when(sessionPool.execute(anyString())).thenReturn(rs);

        Optional<EntityStore.StoredEntity> found = store.findById(TENANT, "x1");
        assertThat(found).isPresent();
        assertThat(found.get().type()).isEqualTo(EntityType.USER); // parseType 兜底
    }

    // ---- findByTenant ----

    @Test
    void findByTenant_whenNoRows_returnsEmptyList() throws Exception {
        ResultSet rs = ok();
        when(rs.rowsSize()).thenReturn(0);
        when(sessionPool.execute(anyString())).thenReturn(rs);

        assertThat(store.findByTenant(TENANT)).isEmpty();
    }

    @Test
    void findByTenant_whenNullResultSet_returnsEmptyList() throws Exception {
        when(sessionPool.execute(anyString())).thenReturn(null);
        assertThat(store.findByTenant(TENANT)).isEmpty();
    }

    @Test
    void findByTenant_whenRowsPresent_returnsAll() throws Exception {
        ResultSet rs = ok();
        when(rs.rowsSize()).thenReturn(2);
        ResultSet.Record row0 = record(Map.of(
                "eid", strVal("u1"), "etype", strVal("user"),
                "score", doubleVal(86.0), "mean", doubleVal(51.6), "stddev", doubleVal(12.9),
                "sc", longVal(720L), "pg", strVal("[]"), "attrs", strVal("{}")));
        ResultSet.Record row1 = record(Map.of(
                "eid", strVal("h1"), "etype", strVal("host"),
                "score", doubleVal(55.0), "mean", doubleVal(0.0), "stddev", doubleVal(0.0),
                "sc", longVal(0L), "pg", strVal("[]"), "attrs", strVal("{}")));
        when(rs.rowValues(0)).thenReturn(row0);
        when(rs.rowValues(1)).thenReturn(row1);
        when(sessionPool.execute(anyString())).thenReturn(rs);

        List<EntityStore.StoredEntity> result = store.findByTenant(TENANT);
        assertThat(result).hasSize(2);
        assertThat(result).extracting(EntityStore.StoredEntity::entityId)
                .containsExactly("u1", "h1");
        assertThat(result).extracting(EntityStore.StoredEntity::type)
                .containsExactly(EntityType.USER, EntityType.HOST);
    }
}
