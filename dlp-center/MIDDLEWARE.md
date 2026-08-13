# dlp-center 中间件使用报告

> 对接「数据防护(DLP)」一级路由后端接口。中间件选型与抽象严格遵循 [design.md](../design.md) §3.4/§3.13 + §4 选型汇总；开发态用 platform-common 的内存实现兜底，生产态替换为真实中间件。

## 1. dlp-center 使用的中间件总览

| 中间件类别（design.md §4） | 推荐选型 | platform-common 抽象 | dev 实现 | 在 dlp-center 的用途 |
|---|---|---|---|---|
| 关系型数据库 §4.1 | PostgreSQL | Spring Data JPA + H2(MODE=PostgreSQL) | H2 in-memory | 策略/版本/部门/报表订阅 的 CRUD（强一致元数据） |
| 全文检索/日志 §4.3 | OpenSearch/ES | `EventSearchStore`/`EventSink` | `InMemoryEventStore` | 六通道审计 + 文件审计时间线检索 |
| 告警检索 §4.3 | ES | `AlertStore` | `InMemoryAlertStore` | DLP 事件检索/处置/批量/关闭（事件即 Alert） |
| 时序/OLAP §4.2 | ClickHouse | `TimeSeriesStore` | `InMemoryTimeSeriesStore` | 合规 SLA 趋势/聚合数据点 |
| 图数据库 §4.5 | NebulaGraph | `GraphStore` | `InMemoryGraphStore` | 数据血缘/数据地图（既有 DlpService；数据发现 data-flow 待续） |
| 对象存储 §4.7 | MinIO(S3/WORM) | `ObjectStore` | `EncryptingObjectStore` | 事件证据/录屏、报表导出文件、外部报送包 |
| 向量数据库 §4.9 | Milvus | `VectorStore` | `InMemoryVectorStore` | AI 证据语义相似检索 |
| 消息总线 §4.4 | Kafka | `EventBus` + `Topics` | `InMemoryEventBus` | 策略发布广播（POLICY_UPDATES topic，stream 热加载） |
| 流处理 §4.4 | Flink | `PolicyRuleMatcher` | （纯逻辑） | 策略模拟回放匹配（与 stream-processor 共用语义） |
| 多租户隔离 §6.4 | tenant_id 贯穿 | `TenantGuard`/`TenantContext` | （ThreadLocal） | 全部数据访问按 tenantId 隔离 |
| 鉴权（共享） | HS256 JWT | `JwtTokenService`/`AuthProperties` | 手写 HS256 | 网关校验 JWT（与 platform-service 同密钥） |

> 未在 dlp-center 使用：Redis（§4.6，设计为次要依赖，本批未触发缓存场景）、Temporal 工作流（§4.12，属 SOAR 域）。

## 2. 功能 → 中间件映射（实证版，标注调用点）

| 二级菜单 / 功能 | 端点 | 使用的中间件 | 调用点（实现类） |
|---|---|---|---|
| **策略中心·策略 CRUD** | `/dlp/policies`(GET/POST/PUT/DELETE) + enable/disable/clone/rollback/batch-status/import/export/templates/action-context | PostgreSQL(JPA+H2) | `DlpPolicyJpaRepository.findByTenantId` / `save` / `delete` |
| **策略中心·发布** | `POST /dlp/policies/{id}/publish` | Kafka(`EventBus` POLICY_UPDATES) + PostgreSQL(版本快照) | `DlpPolicyService.publish` → `eventBus.publish(Topics.POLICY_UPDATES, …)` + `DlpPolicyVersionEntity` |
| **策略中心·模拟** | `POST /dlp/policies/{id}/simulate` + progress/report/publish | Flink(`PolicyRuleMatcher.matches`) + Kafka(`EventBus`) | `DlpSimulateService.runReplay` → `matcher.matches(ruleSpec, event)`；`publish` → `eventBus.publish` |
| **事件中心·列表/详情/处置** | `/dlp/events`(GET/PUT) + batch/batch-action/close | ES(`AlertStore.search/findById/updateStatus`) | `DlpEventService.list/detail/update/batch/close` |
| **事件中心·调查工作台** | `GET /dlp/events/{id}/workbench` | 对象存储(`ObjectStore` put→get) + ES(`AlertStore`) | `DlpEventService.workbench` |
| **事件中心·AI 证据分析** | `GET/POST /dlp/events/{id}/ai-evidence-analysis[/recommendation]` | 向量库(`VectorStore.search`) + 对象存储(`ObjectStore.put`) + ES(`AlertStore`) | `DlpEventService.aiEvidenceAnalysis/aiEvidenceRecommendation` |
| **通道监控·六通道审计** | `GET /dlp/audit/{device\|email\|im\|network\|screen}` | ES(`EventSearchStore.search` by `Channel`) + 对象存储(`ObjectStore` 录屏引用) | `ChannelAuditService.list` |
| **通道监控·文件审计** | `GET /dlp/audit/file` | ES(`EventSearchStore.search` Channel.FILE) | `ChannelAuditService.fileTimeline` |
| **合规报表·模板/历史** | `/dlp/reports/templates` + `/history` | 静态目录（设计为 PostgreSQL，本批种子目录） | `ComplianceReportService.templates/history` |
| **合规报表·生成** | `POST /dlp/reports/generate` + `/generate/{jobId}` | 对象存储(`ObjectStore.put` 报表文件) | `ComplianceReportService.generate` |
| **合规报表·订阅 CRUD** | `/dlp/reports/subscriptions`(GET/POST/PUT/DELETE) | PostgreSQL(JPA+H2) | `ReportSubscriptionJpaRepository` |
| **合规报表·SLA 统计** | `GET /dlp/reports/sla-stats` | 时序(`TimeSeriesStore.write`+`count`) | `ComplianceReportService.slaStats` |
| **外部报送** | `GET /dlp/reports/external-submission` | 对象存储(`ObjectStore` put→get 报送包) | `ComplianceReportService.externalSubmission` |
| **横切·部门树** | `GET /dlp/org/departments` | PostgreSQL(JPA+H2) | `DepartmentJpaRepository.findByTenantId` + 树构建 |
| **数据血缘（既有）** | `GET /dlp/lineage/{assetId}` | 图数据库(`GraphStore.lineage`) | `DlpService.getDataLineage`（既有内部接口） |

## 3. 中间件抽象位置

- 接口与内存实现：`platform-common/src/main/java/com/dlp/platform/common/{storage,detection,tenant,context,api}`。
- 自动注册：`PlatformCommonAutoConfiguration`（`@ConditionalOnMissingBean` 兜底，生产可覆盖为真实中间件）。
- 共享鉴权：`platform-common/common/auth/{JwtTokenService,AuthProperties}` + `common/api/ApiResult`（网关与 platform-service 共用同密钥 JWT）。

## 4. 数据发现菜单（Phase F，已实现）

| 功能 | 设计中间件 | 抽象 | 调用点 |
|---|---|---|---|
| 敏感扫描任务/发现 CRUD | PostgreSQL | JPA+H2(`dlp_scan_tasks`+`dlp_scan_findings`) | `ScanTaskJpaRepository`/`ScanFindingJpaRepository` |
| 敏感扫描状态变更（start/pause/resume/cancel） | Kafka | `EventBus.publish`(POLICY_UPDATES) | `SensitiveScanService.transition` |
| 敏感扫描 SSE 流 | Kafka/SSE | `EventBus`+`SseEmitter`（经网关缓冲式） | `SensitiveScanController.stream`+`streamEvents` |
| 发现证据/处置 | 对象存储 | `ObjectStore.put`+`get` | `SensitiveScanService.findingInsight`/`findingRemediation` |
| 发现数据血缘 | 图数据库 | `GraphStore.lineage` | `SensitiveScanService.buildLineage` |
| 分类管理 | PostgreSQL | JPA+H2(`dlp_classification_categories`+`_labels`) | `ClassificationCategoryJpaRepository`/`ClassificationLabelJpaRepository` |
| 数据流可视化（sankey/risk-paths/file-trace） | 图数据库 | `GraphStore.addRelationship`+`neighbors`+`lineage` | `DataFlowService` |
| 扫描规则包 CRUD + blob 导出 | PostgreSQL | JPA+H2(`dlp_scan_rule_packs`)+`ResponseEntity<byte[]>` | `ScanRulePackJpaRepository`/`ScanRuleService.exportJson` |
| 规则包/规则测试 | Flink | `PolicyRuleMatcher.matches` | `ScanRuleService.test`/`DetectionRuleService.test` |
| 检测规则 CRUD | PostgreSQL | JPA+H2(`dlp_detection_rules`) | `DetectionRuleJpaRepository` |
| 资产应用管控策略 CRUD | PostgreSQL | JPA+H2(`dlp_app_control_policies`) | `AppControlPolicyJpaRepository` |

> 数据发现菜单 5 个二级菜单已全部对接后端。data-map.vue / data-lineage.vue 前端纯本地无 API（跳过）。


## 真数据流实证（Phase R1–R5，2026-07-15）

经合并运行时（dlp-center 单 JVM 装 ingest+stream+dlp，共享 InMemoryEventBus/AlertStore/EventSink/GraphStore/TimeSeriesStore/ObjectStore/VectorStore + H2），全链路真跑、不再罐头：

| 中间件(抽象) | 真数据流实证 | 真机证据 |
|---|---|---|
| Kafka(EventBus) | 模拟 agent→IngestService.publish(raw-events-file)→DetectionProcessor→publish(alert-events)→TimeSeriesBuilder/GraphBuilder/VectorIndexer 订阅 | 日志"检测命中 ruleId=p-007" |
| ES(AlertStore) | 真检测告警落 AlertStore（非 seeder 罐头） | /dlp/events policyName=p-006/p-001 |
| ES(EventSearchStore) | 模拟 agent 上报真 file/device/email/im/network/screen 遥测→EventSink→ChannelAuditService 真检索 | /dlp/audit/device "USB 拷贝敏感文档" |
| ClickHouse(TimeSeriesStore) | TimeSeriesBuilder 订 alert-events 写"alerts"序列→合规 SLA 真聚合 | /dlp/reports/sla-stats 漏斗从真告警数派生 |
| 图库(GraphStore) | GraphBuilder 订 file 遥测写 host→user→file 边→data-flow sankey 真派生 | /dlp/data-flow/sankey host-fin-01→张三→/财务/薪酬.xlsx |
| MinIO(ObjectStore) | 扫描发现洞察 put→get 真证据片段；处置记录 put | /dlp/sensitive-scan/findings/{id}/insight |
| Milvus(VectorStore) | VectorIndexer 订 alert-events 真索引→AI 证据 search 真相似告警 | /dlp/events/{id}/ai-evidence-analysis "基于 5 条语义相似证据" |
| PostgreSQL(JPA+H2) | AgentRegistry/扫描任务/发现/策略/分类/规则/订阅/部门 真持久化 CRUD | /api/agents 5 真 agent；扫描 208 真 finding |
| Flink(PolicyRuleMatcher) | 真扫描扫 agent 文件遥测→匹配 DLP 策略→真 finding；检测匹配→真告警 | 208 finding(ruleId=p-007/p-004)；检测告警(ruleId=p-007) |

**真管线**：模拟 agent(5) → ingest-gateway IngestService → EventBus(raw-events-*) → stream RawEventConsumer(EventSink.persist) + DetectionProcessor(PolicyRuleMatcher→AlertStore + publish alert-events) → TimeSeriesBuilder/GraphBuilder/VectorIndexer(写真 store) → dlp-center 各服务读真 store 返前端。**全链路真数据，非罐头**（除 SSE 经网关仍缓冲式，待 WebClient 改造）。

启动真跑：`java -jar dlp-center/target/dlp-center-0.1.0-SNAPSHOT.jar --dlp.simulator.enabled=true`（+ platform-service:8093 + gateway:8095）。前端 `npm run dev:real`（.env.real: VITE_NITRO_MOCK=false + http://localhost:8095/api）。
