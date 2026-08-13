# XDR 服务域 · 中间件映射报告

依据 `design.md` §3.5（XDR 检测服务域）与 §3.13（业务域↔中间件映射矩阵 XDR 行）。

## §3.13 XDR 行映射（实证落地）

| 中间件（design） | platform-common 抽象 | XDR 落地 |
|---|---|---|
| ES（● 主要） | `AlertStore`（`c.d.p.c.storage.AlertStore`）+ `InMemoryAlertStore` | realtime 告警由 `XdrDataSeeder` 从 `xdr_alerts` 装入 AlertStore；既有 `/api/xdr/alerts/query`（设计文档 Req 5.1–5.4）读 AlertStore |
| Kafka（● 主要） | `EventBus` + `InMemoryEventBus`，Topic `Topics.ALERT_EVENTS` | seeder 发布 alert-events；`XdrDataSeeder.subscribeAlertEvents()`（@PostConstruct）订阅消费侧 |
| ClickHouse（● 主要） | `TimeSeriesStore` + `InMemoryTimeSeriesStore` | 狩猎仪表盘 metrics（weeklyHits/monthlyRuns/convertedEvents）读 TimeSeriesStore.count；网络趋势点同 |
| 图数据库（○ 次要） | `GraphStore` + `InMemoryGraphStore`，`Relationship`/`RelType` | 关联案例图（host→alert→user→ip）与行为图（process→process/network）边由 seeder addRelationship |
| Redis（○ 次要） | — | 暂未使用（设计为次要，当前内存兜底已满足） |
| PostgreSQL（实体/状态） | Spring Data JPA + H2(MODE=PostgreSQL) | `xdr_data` 表承载 18 类数据（item 多行 / blob 单行），`schema.sql` 建表 |
| 对象存储 / 向量库 | 设计映射为空 | 不使用 |

## 18 个 /api/dlp/xdr/* 端点 ↔ 数据源

| 端点（GET） | 数据源 | 中间件 |
|---|---|---|
| alerts/realtime | xdr_data(kind=realtime) | AlertStore 装载（ES） |
| alerts/queue | xdr_data(kind=queue) | AlertStore 装载（ES） |
| alerts/correlation | xdr_data(kind=correlation) | GraphStore 关联边（图） |
| alerts/rules | xdr_data(kind=rule) | JPA |
| hunting/dashboard | xdr_data(hunt_task/hunt_rec) + metrics | TimeSeriesStore（CH） |
| hunting/my-queries | xdr_data(saved_query/query_example) | JPA |
| hunting/shared-queries | xdr_data(shared_query) | JPA |
| hunting/mitre | xdr_data(mitre) | JPA（矩阵/stats 由服务层聚合） |
| endpoint/assets | xdr_data(endpoint_asset) | JPA |
| endpoint/assets/{id} | xdr_data(host_detail, blob) | JPA |
| endpoint/process-memory | xdr_data(process_memory, blob) | JPA |
| endpoint/behavior | xdr_data(behavior, blob) | GraphStore 行为图（图） |
| network/traffic | xdr_data(network_session) | JPA + TimeSeriesStore 趋势 |
| network/ids | xdr_data(ids_alert) | JPA |
| network/sandbox | xdr_data(sandbox, blob) | JPA |
| cloud/container | xdr_data(cloud_container, blob) | JPA |
| cloud/discovery | xdr_data(cloud_discovery, blob) | JPA |
| cloud/serverless | xdr_data(cloud_serverless, blob) | JPA |

## 设计取舍（与计划差异）

- **单表 JSON 载荷**：design §5 列 `Alert`(ES+ClickHouse)、`Incident`(PG) 等独立结构；前端 18 端点为高度嵌套仪表盘型 JSON（host_detail/process_memory/behavior/sandbox/cloud_* 单响应即数十字段）。为可维护性，统一以 `xdr_data(id, tenant_id, kind, seq, payload JSON)` 单表承载，按 kind 区分；item 类由服务层在内存过滤/分页/算 stats·facets（数据量小）。SQL DDL 仍由 `schema.sql` 提供（本目录）。
- **种子在 Java 端**：`data.sql` 手写嵌套 JSON 易错（冒号/转义/编码），种子改由 `XdrDataSeeder`（Map 字面量 + ObjectMapper 序列化）幂等写入，编译器校验。`schema.sql` 为唯一 SQL 文件，落 `xdr-service/src/main/resources/`。
- 响应以 `Map<String,Object>` 由 JSON 载荷 + 服务层计算组装（不写 60+ record），前端只认 JSON 形状，逐字段对齐 `xdr-alert-center.ts` 的 TS 类型。

## 关联

- 既有设计文档层 `com.dlp.platform.xdr.{api,service,config}`（POST /api/xdr/alerts/query、/correlate，Req 5.1–5.4）保留不动，读 AlertStore（ES 抽象）——与新前端层（GET /api/dlp/xdr/*）并存，路径不冲突。
- 网关路由 `/api/dlp/xdr → xdr-service:8086`（排在 `/api/dlp` 通配前，first-match）。
- 多租户：经 platform-common 默认 `TenantContextFilter` 读网关注入的 `X-Tenant-Id`；XDR 无 SSE 端点，无需覆盖 filter。

## 验证

- `./mvnw -pl xdr-service,gateway-service -am test` BUILD SUCCESS（xdr-service 17 + gateway 18 测试）。
- 真机 E2E：经网关 8095，login→token→18 端点全 code:0；中文正确；severity/verdict/tab 过滤生效；分页越界→400。
