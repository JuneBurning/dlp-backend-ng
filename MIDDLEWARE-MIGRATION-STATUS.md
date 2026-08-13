# 中间件落地 / 前后端对接 —— 进度与剩余差异清单

> 记录截至本轮改造：设计文档（design.md）指定的中间件技术栈，哪些已从内存桩替换为真实实现，
> 哪些仍是内存/H2 桩。以及前后端接口对接现状。

## 一、已完成的服务（本轮改造）

以下 4 个服务已完成"内存桩 → 真实中间件"替换，单元/集成测试全部通过（测试仍用 H2 + 内存兜底，
不依赖外部中间件；生产 `application.yml` 走真实中间件）。

| 服务 | 关系型 | 检索 | 图 | 对象存储 | 向量 | 时序/OLAP | 测试 |
|------|--------|------|----|---------|------|-----------|------|
| **platform-service** | PostgreSQL ✅ | — | — | — | — | — | 25 通过 |
| **ueba-service** | — | — | NebulaGraph ✅ | — | — | — | 8 通过 |
| **xdr-service** | PostgreSQL ✅ | OpenSearch ✅ | — | — | — | ClickHouse ✅ | 19 通过 |
| **dlp-center** | PostgreSQL ✅ | OpenSearch ✅ | NebulaGraph ✅ | MinIO ✅ | Milvus ✅ | ClickHouse ✅ | 42 通过 |

### platform-common 中新增的可复用真实实现
所有实现以 `@ConditionalOnProperty` + `@ConditionalOnMissingBean` 注册，通过 profile/属性开关激活，
未激活时回落 `InMemory*` 兜底（测试用）。

- `storage/nebula/NebulaGraphStore`（`GraphStore`）—— `dlp.graph.provider=nebula`
- `storage/opensearch/OpenSearchAlertStore`（`AlertStore`）—— `dlp.search.provider=opensearch`
- `storage/opensearch/OpenSearchEventStore`（`EventSink`+`EventSearchStore`）—— `dlp.search.event-store=opensearch`（opt-in）
- `storage/clickhouse/ClickHouseTimeSeriesStore`（`TimeSeriesStore`，含 trend/countByDimension 聚合）—— `dlp.timeseries.provider=clickhouse`
- `storage/minio/MinioObjectStore`（`ObjectStore`，经 EncryptingObjectStore 静态加密包装）—— `dlp.object.provider=minio`
- `storage/milvus/MilvusVectorStore`（`VectorStore`）—— `dlp.vector.provider=milvus`

### 前端对接现状
- **ueba**：新增 `views/ueba/entity-explorer` 页面 + `api/dlp/ueba.ts`，端到端消费真实后端（实体清单/画像/同类群组/多跳关系图谱），已注册路由。原有富原型页（entity-detail/peer-group/relationship-graph 等）仍用本地 mock（见"剩余差异"）。
- **xdr**：前端 17 个视图已通过 `api/dlp/xdr-alert-center.ts` 接线 `/dlp/xdr/*`，后端数据源已切 PostgreSQL/OpenSearch/ClickHouse。
- **dlp-center**：前端 16 个视图已通过 `api/dlp/*` 接线 `/dlp/*`，后端数据源已切真实中间件。
- **platform-service**：auth/user/menu/users/roles/tenants/audit-logs 已对接前端 core + dlp API。

---

## 二、剩余差异（尚未落地真实中间件）

### 1. 仍跑在 inmem/H2 的服务（8 个，本轮未改）

| 服务 | 现状 | 设计应接入 |
|------|------|-----------|
| policy-service | H2 + JPA | PostgreSQL；策略发布 → Kafka `policy-updates` |
| audit-service | inmem（InMemoryEventStore） | OpenSearch（六通道审计检索）+ ClickHouse（时序）+ MinIO（录屏） |
| investigation-service | inmem | OpenSearch（统一搜索/狩猎）+ MinIO（证据 WORM）+ NebulaGraph（IOC 关联） |
| aidr-service | inmem | Milvus（语义检索）+ OpenSearch（访问日志）+ ClickHouse（用量） |
| compliance-service | inmem | ClickHouse（OLAP 聚合）+ PostgreSQL（模板/调度）+ MinIO（报表导出） |
| zero-trust-service | inmem | PostgreSQL（身份/策略）+ Redis（信任分缓存）+ Kafka（信任事件） |
| soar-service | inmem（SoarStore ConcurrentHashMap） | **Temporal**（工作流）+ PostgreSQL（playbook/任务）+ Redis（队列/幂等） |
| retention-service | inmem | 依赖各存储 TTL/生命周期（ClickHouse TTL、MinIO 生命周期） |

> 说明：这些服务的真实实现所需的 store 抽象大部分已在 platform-common 就绪
>（OpenSearch/ClickHouse/MinIO/Milvus/Nebula），激活它们主要是：加依赖 + 配 provider +（如涉 JPA）H2→PostgreSQL + data.sql 兼容化。soar-service 的 Temporal 与 retention 的分层是例外，需新写适配。

### 2. Kafka 事件总线（EventBus）—— 全平台仍是内存实现

- 现状：`InMemoryEventBus`（platform-common）—— ConcurrentHashMap + 同步扇出。
- 设计：Apache Kafka 作为中央事件总线，解耦采集→检测→存储→响应。
- 影响面：
  - **dlp-center 合并运行时**：ingest + stream + dlp 在单 JVM 内共享一个 InMemoryEventBus 跑
    `agent → ingest → bus → 检测 → AlertStore` 管线。换真 Kafka 需先**拆分合并运行时**为独立进程，
    是一项独立的架构改造（不是简单换 store）。
  - policy 发布、扫描进度、alert-events、信任事件等 topic 均走内存总线。
- 建议：新增 `KafkaEventBus`（`spring-kafka`）实现 `EventBus` 接口 + `dlp.bus.provider=kafka` 开关；
  同时把 dlp-center 拆成 ingest-gateway / stream-processor / dlp 三个独立部署单元。

### 3. Flink 流处理 —— 仍是普通 Java 类模拟

- 现状：`stream-processor` 的 `StreamJobManager` 是 `@Scheduled` 定时 + 内存幂等缓存，
  `DetectionProcessor` 是订阅 InMemoryEventBus 的普通 Spring Bean。
- 设计：Apache Flink 有状态流处理（事件时间、窗口、checkpoint、exactly-once）。
- 影响：Property 2/3（摄取不丢失、检测幂等）当前在内存语义下成立，非 Flink 分布式语义。
- 建议：作为独立较大工作项——把检测拓扑迁移为 Flink 作业（DataStream API），依赖真 Kafka 就位。

### 4. 网关与注册中心

| 组件 | 现状 | 设计 |
|------|------|------|
| API 网关 | 自研 Spring MVC 网关（gateway-service：硬编码路由 + RestClient 转发 + JWT + Resilience4j） | APISIX（compose 已备镜像） |
| 注册/配置中心 | 内存 ServiceRegistry + 硬编码 path→port | Nacos（compose 已备镜像） |

> 自研网关功能可用（限流已接真实 Redis）。若要用 APISIX/Nacos，需把路由规则迁到 APISIX 配置、
> 服务改为向 Nacos 注册。属于可选的治理层替换。

### 5. PostgreSQL RLS（行级安全）未启用

- 设计把 RLS 作为多租户隔离核心；当前隔离靠应用层 `TenantGuard`/`TenantIdValidator` 注入 tenantId 谓词。
- 已迁到 PostgreSQL 的库（platform/xdr/dlp-center）可进一步启用 RLS 策略强化隔离（可选加固）。

### 6. ueba 前端富原型页仍用 mock

- 已接真实数据：新增的 `entity-explorer` 页面。
- 仍是本地 mock：`entity-detail`（1000+ 行）、`peer-group`（热力/z-score）、`relationship-graph`（攻击链）、
  `risk-model`、`attack-coverage`、各 entity-profiles/user-profiles/risk-alerts 页面。
- 原因：这些页面的数据结构（时间线、维度分布、离群解释、攻击技术映射）远超后端 4 个 spec 接口的产出，
  硬接需大幅扩展后端 UEBA（新建 DTO + 存储 + 统计算法），属产品级新功能。

---

## 三、部署配置现状

- `deploy/docker/docker-compose.middleware.yml`：全套中间件镜像已就绪；图库已从 Neo4j 换为 **NebulaGraph**（metad+storaged+graphd v3.8）。
- `deploy/k8s/middleware/15-nebula.yaml`：NebulaGraph 三组件清单（替代原 15-neo4j.yaml）。
- `deploy/k8s/services/00-config.yaml`：新增 PG/OpenSearch/Nebula/ClickHouse/MinIO/Milvus 连接 env + `dlp-mw-secret`；
  platform/xdr/ueba/dlp-center 四个 Deployment 已注入该 secret。

### 连接参数（默认值，均可用环境变量覆盖）
| 中间件 | 默认连接 | 账号 |
|--------|---------|------|
| PostgreSQL | localhost:5432/dlp_platform | dlp / dlp@2026 |
| OpenSearch | https://localhost:9200 | admin / DlpAdmin@2026 |
| NebulaGraph | localhost:9669 | root / nebula（space=dlp_graph） |
| ClickHouse | jdbc:ch://localhost:8123/default | default /（空） |
| MinIO | http://localhost:9100 | dlp_minio / dlp@MinIO2026 |
| Milvus | localhost:19530 | —（collection=dlp_ai_evidence/dlp_vectors，dim=128） |

> ⚠️ Milvus 向量维度默认 128，写入向量维度须一致；AIDR/AI 证据真实向量化（embedding 模型）尚未接入，
> 当前查询向量仍由 demo 逻辑（hashCode 派生）产生，需后续接真实 embedding。

---

## 四、建议的后续优先级

1. **激活现成 store 的服务**（低成本，实现已就绪）：audit / investigation / aidr / compliance / policy / zero-trust
   —— 加依赖 + 配 provider + H2→PostgreSQL + data.sql 兼容化。
2. **Kafka EventBus + 拆分 dlp-center 合并运行时**（中等架构改造）。
3. **Flink 流处理迁移**（较大，依赖 #2）。
4. **Temporal 接入 soar-service**（独立适配）。
5. **APISIX/Nacos 治理层替换**（可选）。
6. **真实 embedding 接入 Milvus 语义检索**、**PostgreSQL RLS 加固**（可选）。
