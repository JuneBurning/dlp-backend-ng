# 设计文档：安全运营平台后端架构（security-platform-backend）

> 本文档为高层架构设计（High-Level Design），面向已用 Vue / vben-admin 实现的大型安全运营 / 数据防泄漏（DLP）平台前端，参考业界最佳实践（Elastic Security、Splunk、Microsoft Sentinel、CrowdStrike Falcon、Palo Alto Cortex XSIAM 等）设计一套全新的后端架构。文档聚焦系统架构、服务/组件划分、数据流以及**中间件选型（推荐方案 + 备选方案 + 选择理由/权衡）**，供后续技术评审与深化设计使用。

---

## Overview
### 概述

本平台是一套融合 **DLP（数据防泄漏）+ XDR（扩展检测响应）+ UEBA（用户实体行为分析）+ SOAR（安全编排自动化响应）+ 零信任 + 合规审计** 的一体化安全运营平台。后端需要支撑的核心能力具有典型的"安全数据湖 + 实时流式检测 + 图谱分析 + 编排响应"特征：

- **海量多通道遥测摄取**：终端 Agent（设备、屏幕、文件操作）、网络流量、邮件、IM、云访问日志、AI 应用访问日志等多路数据源，写入吞吐可达每秒数十万至百万级事件（EPS）。
- **实时流式检测**：策略引擎（DLP 六大通道策略）、检测规则、行为规则需在秒级 / 亚秒级完成匹配、打分、告警。
- **行为分析与图谱**：UEBA 实体画像、同类群组、关系图谱，攻击链、数据血缘均依赖图计算与基线建模。
- **调查取证与全文检索**：统一搜索、威胁狩猎（hunting）、证据分析要求对海量日志进行高性能全文检索与关联查询。
- **编排响应**：SOAR playbook 编排、实时响应（RTR）、动作执行、第三方集成。
- **多租户与合规**：平台化多租户隔离、RBAC、MFA、组织权限、数据保留策略、合规仪表盘与报表。

后端整体采用**云原生微服务 + 事件驱动（Event-Driven）+ 分层存储（热/温/冷）** 的架构范式：以 Kafka 为数据总线解耦采集与处理，以 Flink 为实时流处理引擎，采用"多模存储"策略（关系型 / 时序日志 / 检索 / 图 / OLAP / 对象存储 / 向量）按数据特征分别落地，通过统一 API 网关对前端各业务域暴露服务。

设计目标：**高吞吐摄取、低延迟检测、水平弹性扩展、强多租户隔离、冷热数据分层、安全合规可审计**。

---

## Architecture
### 系统架构

### 2.1 分层总体架构

平台自底向上分为六层：**数据采集层 → 数据总线/流处理层 → 存储层 → 平台服务层（微服务）→ 接入层（网关）→ 前端应用层**，并由横切的**平台基础设施层**（可观测性、配置、服务治理、安全）贯穿。

```mermaid
graph TB
    subgraph FE["前端应用层 (Vue / vben-admin)"]
        WEB["DLP / XDR / UEBA / SOAR / 零信任 / 合规 / 平台管理"]
    end

    subgraph GW["接入层"]
        APIGW["API 网关 (认证/限流/路由/租户识别)"]
        BFF["BFF 聚合层 (可选)"]
    end

    subgraph SVC["平台服务层 (业务微服务域)"]
        S_DLP["DLP 服务域"]
        S_POLICY["策略引擎服务域"]
        S_AUDIT["审计(六通道)服务域"]
        S_XDR["XDR 检测服务域"]
        S_UEBA["UEBA 行为分析服务域"]
        S_ZT["零信任服务域"]
        S_SOAR["SOAR 编排服务域"]
        S_HUNT["调查/狩猎服务域"]
        S_AIDR["AIDR / AI 安全服务域"]
        S_COMP["合规/报表服务域"]
        S_PLAT["平台管理域(租户/RBAC/资产)"]
    end

    subgraph STREAM["数据总线 & 流处理层"]
        KAFKA["Kafka (事件总线)"]
        FLINK["Flink (实时流式检测/聚合/UEBA基线)"]
        ROUTER["采集网关/接入服务 (Ingest Gateway)"]
    end

    subgraph STORE["存储层 (多模持久化)"]
        PG["PostgreSQL (配置/策略/RBAC/租户元数据)"]
        ES["Elasticsearch/OpenSearch (日志检索/调查/狩猎)"]
        CH["ClickHouse (时序事件/OLAP/报表聚合)"]
        GRAPH["图数据库 (关系图谱/攻击链/血缘)"]
        REDIS["Redis (缓存/会话/限流/热基线)"]
        OBJ["对象存储 (证据/录屏/附件)"]
        VEC["向量数据库 (AI证据/语义检索)"]
    end

    subgraph EDGE["数据采集层"]
        AGENT["终端 Agent (设备/文件/屏幕)"]
        NET["网络/邮件/IM 采集器"]
        CLOUD["云/AI 应用日志采集"]
    end

    subgraph INFRA["平台基础设施 (横切)"]
        REG["服务注册发现 + 配置中心"]
        OBS["可观测性 (日志/指标/链路)"]
        SEC["密钥管理/证书/审计"]
    end

    WEB --> APIGW --> BFF --> SVC
    EDGE --> ROUTER --> KAFKA
    KAFKA --> FLINK
    FLINK --> STORE
    SVC --> STORE
    SVC -. 订阅/发布 .-> KAFKA
    SVC -.-> REG
    SVC -.-> OBS
```

### 2.2 事件驱动数据流（采集 → 流处理 → 检测 → 存储 → 查询 → 响应）

```mermaid
graph LR
    A["采集<br/>Agent/网络/邮件/IM/云"] --> B["接入网关<br/>协议解析/鉴权/限流/归一化"]
    B --> C["Kafka<br/>raw-events 分通道 Topic"]
    C --> D["Flink 流处理<br/>解析/富化/策略匹配/打分/UEBA基线"]
    D --> E1["告警/事件<br/>alert-events Topic"]
    D --> F1["ES/OpenSearch<br/>原始+富化日志"]
    D --> F2["ClickHouse<br/>时序事件/指标聚合"]
    D --> F3["图数据库<br/>实体关系/血缘边"]
    E1 --> G["检测/告警服务<br/>去重/关联/事件化"]
    G --> H["SOAR 编排<br/>playbook 触发"]
    H --> I["响应动作<br/>阻断/隔离/通知/RTR"]
    F1 --> Q["查询层<br/>统一搜索/调查/狩猎"]
    F2 --> Q
    F3 --> Q
    Q --> UI["前端展示"]
    I --> UI
```

### 2.3 架构风格与关键决策

| 维度 | 决策 | 说明 |
|------|------|------|
| 服务风格 | 按业务域拆分的微服务 | 与前端 11 个业务域对齐，避免过度拆分成"纳米服务" |
| 通信模式 | 命令用同步 REST/gRPC，事件用 Kafka 异步 | 读写查询走网关同步；遥测/检测/编排走事件驱动 |
| 数据策略 | 多模存储 + 每服务独立数据所有权 | 拒绝"单库通吃"，按数据访问特征选型 |
| 部署形态 | Kubernetes + 容器化 | 弹性伸缩、滚动升级、资源隔离 |
| 多租户 | 逻辑隔离为主 + 关键数据物理隔离可选 | tenant_id 贯穿全链路，检索/存储支持租户路由 |
| 分层存储 | 热(ES/Redis)→温(ClickHouse)→冷(对象存储) | 按数据保留策略自动降冷，控制成本 |

---

## Components and Interfaces
### 组件与服务划分

后端按**业务域微服务**组织，与前端目录一一映射。以下给出各服务域职责、关键接口（伪代码）与所依赖的中间件。

### 3.1 数据采集与接入服务域（Ingest Gateway）

**职责**：接收终端 Agent、网络/邮件/IM/云采集器上报的多通道遥测，完成协议解析、鉴权、限流、字段归一化（ECS 通用 Schema），写入 Kafka 对应 Topic。

**接口**：
```pascal
INTERFACE IngestGateway
  ingestBatch(tenantId, channel, events[]): IngestAck   // channel ∈ {device,email,file,im,network,screen,cloud,ai}
  registerAgent(agentInfo): AgentToken
  heartbeat(agentId): Config                            // 下发采集/策略配置
END INTERFACE
```
**依赖**：Kafka（写入）、Redis（限流/去重/agent 会话）、PostgreSQL（agent 注册元数据）。

### 3.2 策略引擎服务域（Policy）

**职责**：策略总览、6 大通道策略编辑器、策略模拟测试（simulate）、动作定义。负责将策略编译为流处理引擎可加载的规则，热更新到 Flink。

**接口**：
```pascal
INTERFACE PolicyService
  createPolicy(tenantId, channel, ruleSpec): PolicyId
  simulate(policy, sampleEvents[]): SimulationResult    // 回放历史事件评估命中率
  publishPolicy(policyId): PublishAck                   // 推送到检测引擎/规则总线
  listActions(): Action[]
END INTERFACE
```
**依赖**：PostgreSQL（策略/版本）、Kafka（策略变更 `policy-updates` topic）、ClickHouse/ES（模拟回放数据）。

### 3.3 审计（六大通道）服务域（Audit）

**职责**：设备、邮件、文件、IM、网络、屏幕六通道审计事件的查询、检索、导出。

**接口**：
```pascal
INTERFACE AuditService
  query(tenantId, channel, filter, timeRange, page): AuditPage
  getScreenRecording(eventId): ObjectRef                // 指向对象存储录屏
  export(tenantId, channel, filter): ExportJobId
END INTERFACE
```
**依赖**：Elasticsearch/OpenSearch（检索）、ClickHouse（时序聚合）、对象存储（录屏/大文件附件）。

### 3.4 DLP 核心服务域（dlp-center）

**职责**：事件中心、事件处置、闭环事件、调查工作台、数据分级分类、数据地图、数据血缘、敏感数据扫描、批量处置、风险打分、AI 证据分析。

**接口**：
```pascal
INTERFACE DlpService
  listEvents(tenantId, filter): EventPage
  handleEvent(eventId, action, operator): HandleResult
  batchHandle(eventIds[], action): BatchResult
  getRiskScore(eventId): RiskScore
  getDataLineage(assetId): LineageGraph                 // 来自图数据库
  scanSensitiveData(scanJob): ScanResult
END INTERFACE
```
**依赖**：PostgreSQL（事件处置状态/工单）、ES（事件检索）、图数据库（数据血缘/数据地图）、对象存储（证据）、向量数据库（AI 证据语义分析）。

### 3.5 XDR 检测服务域（xdr）

**职责**：alerts、cloud、endpoint、network、hunting 的检测与告警聚合。

**接口**：
```pascal
INTERFACE XdrService
  listAlerts(tenantId, domain, filter): AlertPage       // domain ∈ {cloud,endpoint,network}
  correlate(alertIds[]): IncidentDraft                  // 告警关联成事件
END INTERFACE
```
**依赖**：Kafka（`alert-events`）、ES（告警检索）、ClickHouse（趋势聚合）、图数据库（关联关系）。

### 3.6 UEBA 行为分析服务域（ueba）

**职责**：实体画像、关系图谱、同类群组（peer-group）、风险模型、风险告警、攻击覆盖。核心为基线建模与偏离检测。

**接口**：
```pascal
INTERFACE UebaService
  getEntityProfile(entityId): EntityProfile
  getRelationshipGraph(entityId, depth): Graph          // 图数据库多跳查询
  getPeerGroup(entityId): PeerGroup
  scoreEntity(entityId): RiskScore                       // 基于基线/风险模型
END INTERFACE
```
**依赖**：图数据库（关系图谱/群组）、ClickHouse（行为基线时序）、Flink（在线基线计算）、Redis（热实体基线缓存）。

### 3.7 零信任服务域（zero-trust）

**职责**：身份访问、持续信任评估、微隔离、NAC 网络准入、应用数据访问。

**接口**：
```pascal
INTERFACE ZeroTrustService
  evaluateTrust(subject, resource, context): TrustDecision   // 持续信任评估
  enforcePolicy(sessionId, decision): EnforcementAck
  listSegments(tenantId): Segment[]
END INTERFACE
```
**依赖**：PostgreSQL（身份/策略）、Redis（会话/信任分缓存）、Kafka（信任事件流）、图数据库（访问关系）。

### 3.8 SOAR 编排响应服务域（soar / response-orchestration）

**职责**：playbooks 剧本、actions 动作、jobs 任务、incidents 事件、integrations 集成、RTR 实时响应、metrics 指标。

**接口**：
```pascal
INTERFACE SoarService
  triggerPlaybook(playbookId, incidentCtx): JobId
  executeAction(actionId, params): ActionResult
  getJobStatus(jobId): JobStatus
  registerIntegration(config): IntegrationId
END INTERFACE
```
**依赖**：工作流引擎（Temporal，见 §4.12）、PostgreSQL（playbook 定义/任务状态）、Kafka（事件触发）、Redis（任务队列/幂等）。

### 3.9 调查/狩猎服务域（investigation / hunting）

**职责**：证据管理、RTR、统一搜索、IOC、狩猎工作台、报告。

**接口**：
```pascal
INTERFACE InvestigationService
  unifiedSearch(tenantId, query, timeRange): SearchResult   // 跨源全文检索
  huntByIOC(ioc): HuntResult
  collectEvidence(caseId, refs[]): EvidenceBundle
END INTERFACE
```
**依赖**：ES/OpenSearch（统一搜索/狩猎）、对象存储（证据）、图数据库（IOC 关联）。

### 3.10 AIDR / AI 安全服务域（aidr）

**职责**：AI 应用清单、访问日志、AI 安全中心、合规。语义检索与 AI 风险识别。

**接口**：
```pascal
INTERFACE AidrService
  listAiApps(tenantId): AiApp[]
  queryAccessLogs(filter): LogPage
  semanticSearch(prompt, topK): VectorHit[]                 // 向量检索
END INTERFACE
```
**依赖**：向量数据库（语义检索）、ES（访问日志）、ClickHouse（用量统计）。

### 3.11 合规/报表服务域（compliance / reports）

**职责**：合规仪表盘、报表、指标聚合。

**依赖**：ClickHouse（OLAP 聚合）、PostgreSQL（报表模板/调度）、对象存储（报表导出文件）。

### 3.12 平台管理域（platform / user-mgmt / assets / settings）

**职责**：多租户（tenant-org）、组织权限、集成、运维、订阅；用户管理（users/roles/profiles/mfa/org-chart/audit-log）；资产管理；系统/规则配置。

**接口**：
```pascal
INTERFACE PlatformService
  createTenant(tenantSpec): TenantId
  assignRole(userId, roleId, scope): void
  verifyMfa(userId, code): AuthResult
  getAuditLog(tenantId, filter): AuditLogPage
END INTERFACE
```
**依赖**：PostgreSQL（租户/RBAC/资产/配置，强一致核心）、Redis（会话/权限缓存）、ES（操作审计日志检索）。

### 3.13 业务域 ↔ 中间件映射矩阵

| 业务域 | PostgreSQL | ES/OpenSearch | ClickHouse | 图数据库 | Kafka/Flink | 对象存储 | 向量库 | Redis | 工作流引擎 |
|--------|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| 接入(Ingest) | ○ | | | | ● | | | ● | |
| 策略(Policy) | ● | ○ | ○ | | ● | | | ○ | |
| 审计六通道(Audit) | | ● | ● | | ○ | ● | | | |
| DLP 核心 | ● | ● | ○ | ● | ○ | ● | ○ | ○ | |
| XDR | | ● | ● | ○ | ● | | | ○ | |
| UEBA | ○ | ○ | ● | ● | ● | | | ● | |
| 零信任 | ● | | ○ | ○ | ● | | | ● | |
| SOAR | ● | | ○ | | ● | ○ | | ● | ● |
| 调查/狩猎 | ○ | ● | ○ | ● | | ● | ○ | | |
| AIDR | ○ | ● | ● | | ○ | | ● | | |
| 合规/报表 | ● | | ● | | | ● | | | ○ |
| 平台管理 | ● | ○ | | ○ | | | | ● | |

（● = 主要依赖，○ = 次要依赖）

---

## 中间件选型（推荐方案 + 备选方案 + 理由/权衡）

> 选型原则：优先成熟开源、社区活跃、云原生友好、可水平扩展；在安全数据平台特有的"高写入 + 高检索 + 图分析 + 分层存储"场景下做针对性取舍。

### 4.1 关系型数据库（配置 / 策略 / 租户 / RBAC 元数据）

- **推荐：PostgreSQL 16+**
- **备选：MySQL 8.0 / CockroachDB（分布式）/ TiDB（HTAP）**

| 方案 | 优势 | 劣势/权衡 |
|------|------|-----------|
| **PostgreSQL（推荐）** | 强一致 ACID；JSONB 灵活存策略/配置；行级安全(RLS)天然支持多租户隔离；生态丰富(逻辑复制、分区、扩展) | 单机写扩展有上限，超大规模需分片(Citus)或读写分离 |
| MySQL | 运维人才多、生态成熟 | JSON/RLS/分区能力弱于 PG，复杂查询表达力较弱 |
| CockroachDB | 原生分布式、多活、水平扩展 | 运维复杂、成本高、部分 SQL 兼容性限制 |
| TiDB | HTAP，兼顾事务与分析 | 组件多、资源占用大，中小规模偏重 |

**理由**：元数据规模有限但要求强一致与复杂查询，PostgreSQL 的 **RLS** 对多租户隔离极为契合，JSONB 便于存储策略/规则等半结构化配置。未来若元数据量爆炸再引入 Citus 分片。

### 4.2 时序 / 事件 / 日志存储（海量遥测、审计事件、OLAP）

- **推荐：ClickHouse**
- **备选：Apache Doris / Druid / TimescaleDB**

| 方案 | 优势 | 劣势/权衡 |
|------|------|-----------|
| **ClickHouse（推荐）** | 列存、超高写入吞吐(百万级/秒)、极致压缩(10:1+)、聚合查询快；适合审计事件时序与报表 OLAP；支持 TTL 自动降冷/分层 | 不擅长高频点更新/删除；join 能力弱于 OLTP；需合理设计分区键/排序键 |
| Apache Doris | MPP、MySQL 协议友好、实时聚合强 | 社区规模、生态较 ClickHouse 略小 |
| Druid | 实时摄取 + 时序聚合优秀 | 组件多、运维复杂、明细检索弱 |
| TimescaleDB | 复用 PG 生态、SQL 友好 | 超大规模吞吐/压缩不及 ClickHouse |

**理由**：安全平台事件量巨大且以"写多、按时间范围聚合查询"为主，ClickHouse 的列存 + 压缩 + TTL 分层是成本与性能最佳平衡点，同时承担 §合规/报表的 OLAP 聚合，一库两用（时序事件 + 分析）。

### 4.3 全文检索 / 日志分析引擎（调查、统一搜索、狩猎）

- **推荐：OpenSearch（或 Elasticsearch）**
- **备选：ClickHouse 全文索引 / Quickwit / Loki**

| 方案 | 优势 | 劣势/权衡 |
|------|------|-----------|
| **OpenSearch（推荐）** | 强大全文检索/DSL、聚合、近实时；Security Analytics 插件贴合 SIEM 场景；生态成熟(Dashboards) | 存储成本较高、JVM 调优/分片管理有运维负担；写入放大 |
| Elasticsearch | 功能最全、生态最强 | 许可(SSPL)对商业分发有限制，需评估合规 |
| Quickwit | 对象存储原生、成本低、日志检索快 | 生态年轻，聚合/复杂查询能力弱于 ES |
| Loki | 成本低、与 Grafana 集成好 | 面向标签检索，全文/关联分析弱，不适合调查取证 |

**理由**：统一搜索、威胁狩猎、证据关联需要强全文检索与灵活聚合，OpenSearch 是 SIEM 类平台事实标准，且 Apache-2.0 许可对商业化更友好（规避 ES 的 SSPL 风险）。与 ClickHouse 分工：**ES 负责明细检索/调查，ClickHouse 负责时序聚合/报表**。

### 4.4 消息队列 / 流处理（事件总线 + 实时检测）

- **消息总线推荐：Apache Kafka**；**备选：Apache Pulsar / Redpanda**
- **流处理推荐：Apache Flink**；**备选：Kafka Streams / Spark Structured Streaming**

| 方案 | 优势 | 劣势/权衡 |
|------|------|-----------|
| **Kafka（推荐）** | 事实标准、超高吞吐、生态最完整(Connect/Schema Registry)、持久化重放 | 运维复杂(需 ZK/KRaft)，存算一体扩容成本高 |
| Pulsar | 存算分离、原生多租户、分层存储 | 生态与人才储备不及 Kafka |
| Redpanda | 兼容 Kafka API、无 ZK、低延迟、C++ 高性能 | 商业主导、大规模生产案例较少 |
| **Flink（推荐流处理）** | 真正的流式、事件时间/水位线、状态计算、Exactly-once；适合策略匹配/UEBA 基线/窗口聚合 | 学习曲线陡、状态运维(checkpoint/savepoint)复杂 |
| Kafka Streams | 轻量、嵌入应用、无独立集群 | 复杂状态/大窗口能力弱，跨源关联受限 |
| Spark Streaming | 批流一体、生态成熟 | 微批延迟较高，不适合亚秒级检测 |

**理由**：Kafka 作为解耦采集与检测的中央事件总线，支撑重放与多消费者（检测、存储、UEBA 并行订阅）。Flink 的**事件时间语义 + 有状态窗口计算**是实时策略匹配、行为基线、窗口聚合的最佳引擎，能满足低延迟检测目标。Pulsar 的多租户特性诱人，但 Kafka 生态成熟度与团队熟悉度权衡下更稳妥。

### 4.5 图数据库（UEBA 关系图谱、攻击链、数据血缘）

- **推荐：NebulaGraph（大规模分布式）**
- **备选：Neo4j / JanusGraph / ArangoDB**

| 方案 | 优势 | 劣势/权衡 |
|------|------|-----------|
| **NebulaGraph（推荐）** | 原生分布式、支持百亿级点边、水平扩展；适合大规模 UEBA 关系图谱/攻击链 | 生态/工具链不及 Neo4j，查询语言(nGQL)学习成本 |
| Neo4j | 生态最成熟、Cypher 表达力强、可视化好 | 社区版单机、集群为商业版，超大规模成本高 |
| JanusGraph | 基于 HBase/Cassandra 可扩展、开源 | 运维依赖底层存储、性能调优复杂 |
| ArangoDB | 多模(文档+图)、一库多用 | 超大规模图遍历性能不及专用图库 |

**理由**：UEBA 关系图谱、攻击链、数据血缘的实体与边规模会随遥测持续增长，需分布式可扩展；NebulaGraph 面向超大规模图设计，契合安全场景。若初期规模有限且看重生态与开发效率，可先用 Neo4j 起步、预留迁移抽象层。

### 4.6 缓存 / 会话

- **推荐：Redis（Cluster 模式）**
- **备选：KeyDB / Dragonfly / Memcached**

| 方案 | 优势 | 劣势/权衡 |
|------|------|-----------|
| **Redis（推荐）** | 丰富数据结构、Cluster 水平扩展、Lua/限流/分布式锁、Streams；用于会话、权限缓存、限流、热基线、去重 | 大内存成本高，持久化与主从故障切换需谨慎设计 |
| KeyDB/Dragonfly | 多线程、更高单机吞吐、兼容 Redis 协议 | 社区/生产验证少于 Redis |
| Memcached | 极简高性能纯缓存 | 无持久化/无丰富结构，功能单一 |

**理由**：Redis 数据结构丰富，能一体化承担会话、权限/信任分缓存、限流令牌桶、事件去重、UEBA 热实体基线，通用性最佳。

### 4.7 对象存储（证据、附件、屏幕录像、大文件）

- **推荐：MinIO（自建，S3 兼容）/ 云厂商 S3-兼容对象存储**
- **备选：Ceph / SeaweedFS / 云原生 OSS**

| 方案 | 优势 | 劣势/权衡 |
|------|------|-----------|
| **MinIO（推荐）** | S3 API 兼容、高性能、私有化部署友好、纠删码、对象锁(WORM)满足证据合规 | 超大规模运维需专业能力，需规划多节点扩容 |
| Ceph | 统一块/文件/对象、成熟稳定 | 运维复杂度高、资源占用大 |
| SeaweedFS | 海量小文件性能好、架构轻 | 生态/企业支持较弱 |
| 云 OSS(S3/OSS/COS) | 免运维、无限扩展、生命周期分层 | 私有化/合规受限，出云成本 |

**理由**：屏幕录像、证据附件、报表导出等大对象存储需求大，MinIO 的 **S3 兼容 + 对象锁(WORM)** 满足证据不可篡改的合规要求，且支持私有化部署。作为冷层承接 ES/ClickHouse 降冷数据。

### 4.8 OLAP / 分析型数据库（报表、合规仪表盘、聚合）

- **决策：复用 §4.2 的 ClickHouse**（备选 Doris / StarRocks）

**理由**：为避免技术栈膨胀，报表与合规仪表盘的聚合分析直接复用 ClickHouse。若未来出现高并发多维即席分析（大量前端并发下钻），可引入 **StarRocks/Doris** 作为专用 MPP 加速层。

### 4.9 向量数据库（AIDR、AI 证据分析、语义检索）

- **推荐：Milvus**
- **备选：Qdrant / Weaviate / pgvector（PostgreSQL 扩展）**

| 方案 | 优势 | 劣势/权衡 |
|------|------|-----------|
| **Milvus（推荐）** | 面向大规模向量、分布式、多索引(HNSW/IVF)、生态成熟 | 组件较重、运维成本 |
| Qdrant | 轻量、Rust 高性能、过滤检索强 | 超大规模分布式能力略弱 |
| Weaviate | 内建向量化/混合检索 | 资源占用较高 |
| pgvector | 复用 PG、运维简单、事务一致 | 大规模(千万级+)性能与扩展有限 |

**理由**：AI 证据语义分析、AIDR 语义检索需大规模向量相似检索，Milvus 扩展性最佳。**渐进策略**：初期向量规模小可先用 pgvector 复用 PostgreSQL，规模增长后迁移 Milvus。

### 4.10 API 网关 / 服务注册发现 / 配置中心

- **API 网关推荐：Kong / APISIX**；备选：Spring Cloud Gateway、Envoy
- **服务注册发现 + 配置中心推荐：Nacos**（或 Consul + K8s Service）

| 方案 | 优势 | 劣势/权衡 |
|------|------|-----------|
| **APISIX / Kong（推荐网关）** | 高性能、插件丰富(认证/限流/JWT/租户路由)、动态配置 | 需独立运维；插件生态学习成本 |
| Spring Cloud Gateway | 与 Java 微服务集成好 | 性能与语言绑定 |
| **Nacos（推荐注册/配置）** | 注册发现 + 配置中心一体、动态推送、支持多环境 | 需独立集群、AP/CP 模式选择 |
| Consul | 多数据中心、健康检查强 | 配置中心能力弱于 Nacos |
| K8s 原生(Service+ConfigMap) | 无额外组件、云原生 | 动态配置推送/灰度能力弱 |

**理由**：APISIX 高性能且插件化，适合承担统一认证、限流、**多租户路由（按 tenant_id 路由/隔离）**；Nacos 一体化提供服务发现与动态配置（策略/规则热更新配合）。若已全面 K8s 化，可用 Service Mesh（Istio）替代部分治理。

### 4.11 可观测性（日志 / 指标 / 链路追踪）

- **推荐：OpenTelemetry（采集标准）+ Prometheus（指标）+ Grafana（可视化）+ Tempo/Jaeger（链路）+ Loki（平台自身日志）**

| 维度 | 推荐 | 备选 |
|------|------|------|
| 采集标准 | OpenTelemetry | 各语言 SDK 直连 |
| 指标 | Prometheus + Grafana | VictoriaMetrics（超大规模） |
| 链路追踪 | Tempo / Jaeger | Zipkin、SkyWalking |
| 平台日志 | Loki | ELK（与业务 ES 隔离部署） |

**理由**：OpenTelemetry 作为厂商中立标准统一埋点；平台自身可观测性数据与**业务安全数据物理隔离**，避免相互影响与成本混淆。VictoriaMetrics 在指标基数极大时可作 Prometheus 替代。

### 4.12 工作流 / 编排引擎（SOAR playbooks）

- **推荐：Temporal**
- **备选：Camunda / Cadence / Argo Workflows**

| 方案 | 优势 | 劣势/权衡 |
|------|------|-----------|
| **Temporal（推荐）** | 持久化工作流、自动重试/补偿、长时任务(等待人工审批)、代码即流程；契合 playbook 有状态编排 | 学习曲线、需独立集群与存储 |
| Camunda | BPMN 可视化、业务人员友好 | 面向传统 BPM，高并发/代码化编排稍逊 |
| Cadence | Temporal 前身、能力接近 | 社区活跃度不及 Temporal |
| Argo Workflows | K8s 原生、DAG 任务 | 面向批处理/CI，弱在长时人工交互 |

**理由**：SOAR playbook 常含**长时运行、人工审批节点、失败重试与补偿、跨系统集成调用**，Temporal 的持久化工作流与可靠执行语义最契合；可视化编辑可在前端自建，底层交由 Temporal 执行。

### 4.13 选型汇总表

| 类别 | 推荐 | 主要备选 | 关键理由 |
|------|------|----------|----------|
| 关系型数据库 | PostgreSQL | MySQL / CockroachDB / TiDB | RLS 多租户、JSONB、强一致 |
| 时序/事件/OLAP | ClickHouse | Doris / Druid | 高写入、列存压缩、TTL 分层 |
| 全文检索 | OpenSearch | Elasticsearch / Quickwit | SIEM 事实标准、Apache 许可 |
| 消息总线 | Kafka | Pulsar / Redpanda | 生态成熟、重放、高吞吐 |
| 流处理 | Flink | Kafka Streams / Spark | 事件时间、有状态、低延迟 |
| 图数据库 | NebulaGraph | Neo4j / JanusGraph | 分布式、超大规模图 |
| 缓存/会话 | Redis | KeyDB / Dragonfly | 结构丰富、通用性强 |
| 对象存储 | MinIO | Ceph / 云 OSS | S3 兼容、WORM 证据合规 |
| 向量数据库 | Milvus | Qdrant / pgvector | 大规模向量检索 |
| API 网关 | APISIX | Kong / Envoy | 高性能、多租户路由 |
| 注册/配置 | Nacos | Consul / K8s | 发现+配置一体、动态推送 |
| 可观测性 | OTel+Prom+Grafana+Tempo | SkyWalking / VM | 标准中立、生态成熟 |
| 工作流引擎 | Temporal | Camunda / Argo | 持久化长时编排、重试补偿 |

---

## Data Models
### 数据模型

高层核心领域模型（伪代码，落地时按各存储引擎细化）：

```pascal
STRUCTURE TelemetryEvent            // Kafka/ES/ClickHouse，归一化遥测(ECS 风格)
  eventId: UUID
  tenantId: TenantId
  channel: Enum{device,email,file,im,network,screen,cloud,ai}
  timestamp: DateTime
  source: {agentId, host, user, ip}
  payload: JSON                     // 通道特定字段
  labels: Map<String,String>
END STRUCTURE

STRUCTURE Alert                     // ES + ClickHouse
  alertId: UUID
  tenantId: TenantId
  ruleId: PolicyId
  severity: Enum{low,medium,high,critical}
  riskScore: Float
  entities: EntityRef[]
  relatedEventIds: UUID[]
  status: Enum{new,investigating,closed}
END STRUCTURE

STRUCTURE Incident                  // PostgreSQL(状态) + 关联 ES/图
  incidentId: UUID
  tenantId: TenantId
  alertIds: UUID[]
  assignee: UserId
  playbookRuns: JobId[]
  timeline: TimelineItem[]
END STRUCTURE

STRUCTURE Policy                    // PostgreSQL(JSONB)
  policyId: UUID
  tenantId: TenantId
  channel: Channel
  ruleSpec: JSON                    // 条件/动作/阈值
  version: Int
  status: Enum{draft,published,disabled}
END STRUCTURE

STRUCTURE Entity                    // 图数据库顶点
  entityId: UUID
  type: Enum{user,host,asset,file,application}
  attributes: Map
  baseline: BehaviorBaseline        // ClickHouse/Redis 存基线明细
END STRUCTURE

STRUCTURE Relationship              // 图数据库边
  from: EntityId
  to: EntityId
  relType: Enum{access,transfer,communicate,derive}  // derive=数据血缘
  weight: Float
  observedAt: DateTime
END STRUCTURE

STRUCTURE Evidence                  // 对象存储 + 元数据 PG
  evidenceId: UUID
  caseId: UUID
  objectRef: S3Ref                  // 录屏/附件/大文件, WORM 锁
  hash: SHA256                      // 完整性校验
END STRUCTURE

STRUCTURE Tenant                    // PostgreSQL(RLS 隔离键)
  tenantId: UUID
  name: String
  dataRetentionDays: Int
  isolationMode: Enum{logical,physical}
END STRUCTURE
```

**多租户隔离键**：所有数据实体强制携带 `tenantId`，贯穿 Kafka 分区键、ES 索引/别名、ClickHouse 分区、图数据库空间、对象存储前缀，实现全链路租户路由与隔离。

---

## 非功能性设计考量

### 6.1 高吞吐摄取
- 接入网关无状态、水平扩展；Kafka 按 `channel + tenantId` 分区并行；批量压缩上报（gzip/zstd）。
- 背压与削峰：Kafka 作为缓冲，Flink 消费速率自适应；Agent 侧本地缓存 + 断点续传。

### 6.2 低延迟检测
- Flink 有状态流处理实现亚秒级策略匹配与打分；热规则/基线缓存于 Redis。
- 检测与存储解耦：告警先出流（`alert-events`），存储异步落地，不阻塞检测路径。

### 6.3 横向扩展
- 全组件容器化 + K8s HPA 自动伸缩；存储层各自具备水平扩展能力（ClickHouse 分片、ES 分片、Nebula 分布式、Kafka 分区）。
- 无状态服务 + 有状态存储分离，故障隔离。

### 6.4 多租户隔离
- 逻辑隔离：`tenantId` + PostgreSQL RLS + ES 索引别名 + ClickHouse 分区 + 网关租户路由。
- 物理隔离（高保障租户）：独立索引/独立库/独立 Kafka Topic，`isolationMode` 控制。

### 6.5 数据保留与冷热分层
- **热层**（近 7-30 天）：ES + Redis，支撑实时查询/检测。
- **温层**（数月）：ClickHouse，聚合与趋势分析。
- **冷层**（长期/合规归档）：MinIO 对象存储，WORM 锁 + 生命周期策略。
- 依据 `Tenant.dataRetentionDays` 通过 TTL/生命周期自动降冷与清理。

### 6.6 安全与合规
- 传输 TLS、静态加密（存储层 + 对象存储 SSE）；密钥经 Vault/KMS 管理。
- 全链路审计日志（不可篡改，写入 WORM）；RBAC + MFA + 零信任持续评估。
- 证据链完整性：Evidence 哈希校验 + 对象锁，满足取证合规。

---

## Dependencies
### 依赖与部署

| 类别 | 组件 |
|------|------|
| 编排平台 | Kubernetes、Helm |
| 服务治理 | APISIX（网关）、Nacos（注册/配置）、可选 Istio |
| 数据总线/流 | Kafka（KRaft 模式）、Flink |
| 存储 | PostgreSQL、ClickHouse、OpenSearch、NebulaGraph、Redis Cluster、MinIO、Milvus |
| 编排引擎 | Temporal |
| 可观测性 | OpenTelemetry、Prometheus、Grafana、Tempo/Jaeger、Loki |
| 安全基础设施 | Vault/KMS、cert-manager |
| CI/CD | GitOps（ArgoCD）、容器镜像仓库 |

---

## Error Handling
### 错误处理与容错

| 场景 | 处理策略 | 恢复机制 |
|------|----------|----------|
| 采集网关过载 | Kafka 缓冲削峰 + Agent 本地缓存/断点续传 + 网关限流(APISIX) | 消费恢复后重放，Agent 断线重连补传 |
| Flink 作业失败 | Checkpoint/Savepoint 状态快照 + Exactly-once 语义 | 从最近 checkpoint 自动恢复，不丢不重 |
| 存储写入失败(ES/CH) | 写入 Kafka DLQ(死信队列) + 指数退避重试 | 后台重放死信，保证最终落地 |
| 图数据库多跳查询超时 | 限制遍历深度 + 查询超时熔断 + 结果缓存(Redis) | 降级返回部分子图，异步补全 |
| SOAR playbook 动作失败 | Temporal 自动重试 + 补偿事务(saga) | 人工介入节点 + 幂等重放 |
| 租户数据越权访问 | RLS/网关租户校验拦截 | 记录安全审计并告警 |
| 依赖组件不可用 | 熔断降级 + 健康检查摘除 | K8s 自愈重启 + 多副本故障转移 |

**通用原则**：检测路径与存储路径解耦，存储故障不影响实时检测；所有异步处理具备幂等键与死信兜底；关键操作全程审计。

## Testing Strategy
### 测试策略

**单元测试**：各微服务领域逻辑（策略编译、风险打分、信任评估）覆盖核心分支与边界。

**集成测试**：使用 Testcontainers 拉起 Kafka/PostgreSQL/ES/ClickHouse/Redis 依赖，验证端到端数据流（采集→Kafka→Flink→存储→查询）。

**流处理测试**：Flink MiniCluster 回放历史事件，验证策略匹配、窗口聚合、UEBA 基线计算的正确性与 Exactly-once 语义。

**性能/压测**：以目标 EPS（每秒事件数）压测摄取链路与检测延迟；验证水平扩展线性度与背压表现。

**多租户隔离测试**：构造跨租户访问用例，验证 RLS/索引隔离/网关路由不发生数据越权。

**混沌测试**：注入组件故障（Kafka broker 宕机、ES 节点失联）验证容错与自愈。

## Correctness Properties
### 正确性属性

系统需满足以下高层正确性属性（后续可细化为可测试断言）：

### Property 1: 租户隔离性
∀ 查询 q，其返回结果集中所有记录的 `tenantId` 必等于请求上下文的 `tenantId`（无跨租户泄露）。

### Property 2: 摄取不丢失
∀ 成功 ack 的遥测事件 e，e 最终必被持久化到至少一个目标存储（At-least-once 落地），检测路径保证 Exactly-once。

### Property 3: 检测幂等性
同一事件重复投递不产生重复告警（以 `eventId + ruleId` 为幂等键去重）。

### Property 4: 策略一致性
已 publish 的策略版本 v，检测引擎在有限时间内收敛到 v（策略热更新最终一致）。

### Property 5: 证据完整性
∀ 证据对象 ev，其存储哈希与登记哈希一致且对象处于 WORM 锁定（不可篡改）。

### Property 6: 编排可靠性
∀ 触发的 playbook run，其最终状态 ∈ {completed, failed, compensated}，不存在悬挂中间态（Temporal 保证）。

### Property 7: 数据保留合规
∀ 记录 r，其留存时长 ≤ 所属租户的 `dataRetentionDays`，到期自动降冷/清理。

## 后续步骤

本高层设计确定了系统架构、服务划分、数据流与中间件选型。后续可推进：
1. **需求文档（Requirements）**：基于本设计反推并正式化各业务域功能需求与验收标准。
2. **详细设计（Low-Level Design）**：细化关键服务接口契约、Flink 作业拓扑、各存储 Schema 与索引策略。
3. **容量与成本评估**：基于目标 EPS/租户数测算集群规模与分层存储成本。
