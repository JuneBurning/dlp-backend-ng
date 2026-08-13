# Implementation Plan: 安全运营平台后端（security-platform-backend）

## Overview

本实现计划将《安全运营平台后端架构设计文档》转化为一系列可增量交付的编码任务，采用 **Java（Spring Boot 微服务）** 实现。计划遵循设计中的事件驱动 + 多模存储范式：以共享内核（租户上下文、遥测事件模型、错误模型、多租户隔离基础设施）为起点，逐个交付 12 个业务服务域，再实现流处理、持久化保证、证据完整性、保留分层、加密与容错等横切能力，最后完成端到端集成装配。

每个任务都建立在前序任务之上，最终把各组件接线成完整系统，避免出现孤立、未集成的代码。属性测试任务直接对应设计文档"正确性属性（Property 1–7）"，单元/集成测试任务标记为可选（`*`）。

技术栈假设（来自设计文档）：Spring Boot、Kafka、Flink、PostgreSQL、OpenSearch、ClickHouse、NebulaGraph、Redis、MinIO、Milvus、Temporal。测试使用 JUnit 5 + jqwik（属性测试）+ Testcontainers（集成测试）。

## Tasks

- [x] 1. 搭建工程骨架与共享内核
  - [x] 1.1 初始化多模块 Maven/Gradle 工程与共享内核模块
    - 创建多模块工程结构（`platform-common`、各服务域模块、`stream-processor`）
    - 在 `platform-common` 中定义 `TenantContext`、`ErrorResponse`、统一分页 `Page<T>` 与校验异常类型
    - 配置 JUnit 5、jqwik、Testcontainers 测试框架依赖
    - _Requirements: 13.3, 13.4_

  - [x] 1.2 定义核心领域模型与枚举
    - 实现 `TelemetryEvent`、`Alert`、`Incident`、`Policy`、`Entity`、`Relationship`、`Evidence`、`Tenant` 等模型类（含 `tenantId` 非空约束）
    - 定义通道枚举 `Channel{device,email,file,im,network,screen,cloud,ai}` 与状态枚举
    - _Requirements: 13.4, 2.7_

  - [x] 1.3 实现租户上下文解析与校验过滤器
    - 编写请求过滤器/拦截器从上下文提取 `tenantId`，缺失或格式非法时拒绝并返回错误
    - 提供 `TenantGuard` 工具用于在数据访问层强制注入 `tenantId` 谓词
    - _Requirements: 13.1, 13.3_

  - [x]* 1.4 编写租户隔离属性测试
    - **Property 1: 租户隔离性**
    - **Validates: Requirements 13.1**
    - 生成任意跨租户查询，断言返回结果集所有记录 `tenantId` 等于上下文 `tenantId`

- [x] 2. 实现多通道遥测摄取（Ingest Gateway）
  - [x] 2.1 实现遥测批次接收与归一化
    - 实现 `ingestBatch(tenantId, channel, events[])`：鉴权、批次大小/条数校验（≤10,000 条、≤10 MB）、ECS 字段映射与非必填补空，写入 Kafka 对应通道 Topic 并返回 `IngestAck`
    - 超限批次拒绝并返回批次超限错误；鉴权失败拒绝并返回鉴权错误
    - _Requirements: 1.1, 1.2, 1.3, 1.4_

  - [x] 2.2 实现 Agent 注册与心跳
    - 实现 `registerAgent(agentInfo)`：校验必填元数据、持久化元数据、签发有效期 ≤24h 的令牌；缺字段拒绝
    - 实现 `heartbeat(agentId)`：2 秒内返回采集/策略配置与配置版本
    - _Requirements: 1.5, 1.6, 1.7_

  - [x] 2.3 实现租户上报限流
    - 基于 Redis 令牌桶对超阈值请求限流，返回含建议重试等待时长的限流响应
    - _Requirements: 1.8_

  - [x]* 2.4 编写 Ingest Gateway 单元测试
    - 测试批次超限、鉴权失败、注册缺字段、限流等边界与错误分支
    - _Requirements: 1.2, 1.4, 1.6, 1.8_

- [x] 3. 实现策略引擎服务域（Policy）
  - [x] 3.1 实现策略创建与校验
    - 实现 `createPolicy(tenantId, channel, ruleSpec)`：结构/字段校验、≤1 MB 校验，持久化并置为 `draft`，返回 `PolicyId`；校验失败拒绝且不持久化
    - 维护单调递增版本号与状态机（draft/published/disabled）
    - _Requirements: 2.1, 2.2, 2.7_

  - [x] 3.2 实现策略模拟测试
    - 实现 `simulate(policy, sampleEvents[])`：回放 ≤10,000 条样本，30 秒内返回含每条命中结果的 `SimulationResult`
    - _Requirements: 2.3_

  - [x] 3.3 实现策略发布与规则总线推送
    - 实现 `publishPolicy(policyId)`：校验状态（draft/published 可发布，disabled 拒绝），将变更发布到 `policy-updates` Topic 并置为 `published`
    - _Requirements: 2.4, 2.5_

  - [x]* 3.4 编写策略校验与状态机单元测试
    - 测试超大 ruleSpec、非法字段、disabled 发布拒绝等分支
    - _Requirements: 2.2, 2.5, 2.7_

- [x] 4. 检查点 - 确保共享内核、摄取与策略测试通过
  - Ensure all tests pass, ask the user if questions arise.

- [x] 5. 实现实时流处理引擎（Stream Processor / Flink）
  - [x] 5.1 实现事件解析、富化与策略匹配拓扑
    - 构建 Flink 作业：消费 raw-events、解析富化、加载已发布策略版本进行匹配打分，输出 `alert-events`
    - 实现策略版本热加载：发布后 30 秒内收敛采用新版本
    - _Requirements: 2.6_

  - [x] 5.2 实现检测幂等去重
    - 以 `eventId + ruleId` 组合为幂等键去重，保证重复输入仅产生 1 条检测输出，保留首次告警
    - _Requirements: 5.5, 14.2_

  - [x]* 5.3 编写策略一致性属性测试
    - **Property 4: 策略一致性**
    - **Validates: Requirements 2.6**

  - [x]* 5.4 编写检测幂等性属性测试
    - **Property 3: 检测幂等性**
    - **Validates: Requirements 5.5, 14.2**

- [x] 6. 实现遥测持久化保证与死信兜底
  - [x] 6.1 实现 at-least-once 落地与消费者
    - 实现从 Kafka 落地到目标存储（ES/ClickHouse）的消费者，ack 后 5 秒内至少落地一个目标存储
    - _Requirements: 14.1, 14.5_

  - [x] 6.2 实现死信队列与指数退避重试
    - 写入失败进入 DLQ，按初始 1s、倍增 2、上限 60s 退避重试最多 10 次；耗尽后保留于 DLQ 并触发持久化失败告警
    - _Requirements: 14.3, 14.4_

  - [x]* 6.3 编写摄取不丢失属性测试
    - **Property 2: 摄取不丢失**
    - **Validates: Requirements 14.1, 14.5**

- [x] 7. 实现审计（六大通道）服务域（Audit）
  - [x] 7.1 实现审计查询与分页
    - 实现 `query(tenantId, channel, filter, timeRange, page)`：通道/时间范围/分页参数校验（页码≥1、每页1-100默认20），基于 OpenSearch/ClickHouse 返回 `AuditPage`（含总记录数与总页数）；非法参数拒绝
    - _Requirements: 3.1, 3.2_

  - [x] 7.2 实现录屏引用与导出任务
    - 实现 `getScreenRecording(eventId)` 返回对象存储引用，不存在/不可用时返回错误
    - 实现 `export(...)`：创建异步导出任务返回 `ExportJobId`，匹配记录 >100,000 时拒绝
    - _Requirements: 3.3, 3.4, 3.5, 3.6_

  - [x]* 7.3 编写审计查询单元测试
    - 测试非法通道、时间范围倒置、分页越界、导出超限等分支
    - _Requirements: 3.2, 3.6_

- [x] 8. 实现 DLP 核心服务域（dlp-center）
  - [x] 8.1 实现事件查询与分页
    - 实现 `listEvents(tenantId, filter)`：参数校验、返回 `EventPage`（默认20/最大100、含总条数与页码），空结果返回空列表且总数为0
    - _Requirements: 4.1, 4.2, 4.3_

  - [x] 8.2 实现单事件与批量处置
    - 实现 `handleEvent(eventId, action, operator)` 返回 `HandleResult`；不存在事件或不支持动作时报错
    - 实现 `batchHandle(eventIds[], action)`：≤500 个，返回含成功/失败计数与失败原因的 `BatchResult`；超 500 拒绝
    - _Requirements: 4.4, 4.5, 4.6, 4.7_

  - [x] 8.3 实现风险打分、数据血缘与敏感数据扫描
    - 实现 `getRiskScore(eventId)` 返回 0-100 评分；`getDataLineage(assetId)` 返回最多 5 层的 `LineageGraph`（图数据库）；`scanSensitiveData(scanJob)` 返回 `ScanResult`
    - 目标不存在/无效时返回相应错误
    - _Requirements: 4.8, 4.9, 4.10, 4.11, 4.12_

  - [x]* 8.4 编写 DLP 处置与打分单元测试
    - 测试无效分页、批量超限、目标不存在、评分越界等分支
    - _Requirements: 4.2, 4.7, 4.8, 4.10_

- [x] 9. 检查点 - 确保流处理、持久化、审计与 DLP 测试通过
  - Ensure all tests pass, ask the user if questions arise.

- [x] 10. 实现 XDR 检测服务域（xdr）
  - [x] 10.1 实现告警查询与关联
    - 实现 `listAlerts(tenantId, domain, filter)`：域（cloud/endpoint/network）与分页校验，返回 `AlertPage`；非法参数拒绝
    - 实现 `correlate(alertIds[])`：2-500 个且均存在时生成 `IncidentDraft`（含全部告警与草稿状态）；否则拒绝
    - _Requirements: 5.1, 5.2, 5.3, 5.4_

  - [x]* 10.2 编写 XDR 查询与关联单元测试
    - 测试非法域、分页越界、关联数量越界、含不存在告警等分支
    - _Requirements: 5.2, 5.4_

- [x] 11. 实现 UEBA 行为分析服务域（ueba）
  - [x] 11.1 实现实体画像、同类群组与风险评分
    - 实现 `getEntityProfile(entityId)`、`getPeerGroup(entityId)`、`scoreEntity(entityId)`（0-100，基于基线/风险模型）
    - 实体不存在时拒绝并返回错误，不返回任何数据
    - _Requirements: 6.1, 6.4, 6.5, 6.6_

  - [x] 11.2 实现多跳关系图谱与超时熔断
    - 实现 `getRelationshipGraph(entityId, depth)`：depth 1-6 校验，图数据库多跳查询；超出范围拒绝
    - 查询超过超时阈值（默认5s，可配1-30s）时熔断并返回已完成跳数的部分子图并标示受限
    - _Requirements: 6.2, 6.3, 6.7_

  - [x]* 11.3 编写 UEBA 单元测试
    - 测试深度越界、实体不存在、超时熔断返回部分子图等分支
    - _Requirements: 6.3, 6.6, 6.7_

- [x] 12. 实现零信任服务域（zero-trust）
  - [x] 12.1 实现持续信任评估与策略执行
    - 实现 `evaluateTrust(subject, resource, context)`：500ms 内返回 `TrustDecision`（放行/拒绝/二次验证）；缺必需上下文字段时拒绝
    - 实现 `enforcePolicy(sessionId, decision)` 返回 `EnforcementAck`；会话不存在/失效时不执行并返回相应确认
    - _Requirements: 7.1, 7.2, 7.3, 7.4_

  - [x] 12.2 实现微隔离网段查询
    - 实现 `listSegments(tenantId)` 返回网段列表，无网段时返回空列表
    - _Requirements: 7.5_

  - [x]* 12.3 编写零信任单元测试
    - 测试缺失上下文、无效会话、空网段等分支
    - _Requirements: 7.2, 7.4, 7.5_

- [x] 13. 实现 SOAR 编排响应服务域（soar）
  - [x] 13.1 实现 playbook 触发与集成注册
    - 实现 `triggerPlaybook(playbookId, incidentCtx)`：校验 playbook 与事件上下文存在，启动 `Playbook_Run` 返回 `JobId`；无效资源拒绝
    - 实现 `registerIntegration(config)` 返回 `IntegrationId`
    - _Requirements: 8.1, 8.2, 8.7_

  - [x] 13.2 实现动作执行与任务状态查询
    - 实现 `executeAction(actionId, params)`：参数校验通过后执行返回 `ActionResult`；校验失败拒绝且不改状态
    - 实现 `getJobStatus(jobId)` 返回 `JobStatus ∈ {pending,running,completed,failed,compensated}`；不存在返回错误
    - _Requirements: 8.3, 8.4, 8.5, 8.6_

  - [x] 13.3 实现重试、补偿与最终状态保证
    - 基于 Temporal 实现失败重试（最多3次，指数退避初始1s倍数2上限30s）与补偿事务
    - 保证每个 `Playbook_Run` 最终状态 ∈ {completed, failed, compensated}
    - _Requirements: 8.8, 8.9, 8.10_

  - [x]* 13.4 编写编排可靠性属性测试
    - **Property 6: 编排可靠性**
    - **Validates: Requirements 8.8**

- [x] 14. 检查点 - 确保 XDR、UEBA、零信任与 SOAR 测试通过
  - Ensure all tests pass, ask the user if questions arise.

- [x] 15. 实现调查/狩猎服务域与证据完整性（investigation）
  - [x] 15.1 实现统一搜索与 IOC 狩猎
    - 实现 `unifiedSearch(tenantId, query, timeRange)`：查询长度1-1024、时间范围有效且跨度≤90天校验，5秒内返回 `SearchResult`（≤1000 条），空命中返回空结果集且总数0；非法参数拒绝
    - 实现 `huntByIOC(ioc)`：IOC 类型/格式校验（IP/域名/URL/文件哈希/邮箱），10 秒内返回 `HuntResult`；无效拒绝
    - _Requirements: 9.1, 9.2, 9.3, 9.4, 9.5_

  - [x] 15.2 实现证据收集与打包
    - 实现 `collectEvidence(caseId, refs[])`：1-500 条有效引用，返回含全部条目的 `EvidenceBundle`；案件不存在/引用为空或超限/无法解析时拒绝
    - _Requirements: 9.6, 9.7_

  - [x] 15.3 实现证据 WORM 锁定与哈希登记
    - 证据存入 Object_Store 后计算内容哈希、登记并以 WORM 模式锁定；哈希计算/登记失败时不标记可用、保留原始数据并返回错误
    - WORM 锁定且未到保留期（默认≥180天）时拒绝修改/删除并返回错误
    - _Requirements: 15.1, 15.4, 15.5_

  - [x] 15.4 实现证据完整性校验
    - 实现完整性校验：5秒内重算存储哈希与登记哈希逐字节比对，一致判定完整；不一致标记受损、保留原始登记哈希并告警
    - _Requirements: 15.2, 15.3_

  - [x]* 15.5 编写证据完整性属性测试
    - **Property 5: 证据完整性**
    - **Validates: Requirements 15.1, 15.2**

  - [x]* 15.6 编写调查搜索与狩猎单元测试
    - 测试查询越界、时间范围非法、IOC 格式错误、证据引用超限等分支
    - _Requirements: 9.3, 9.5, 9.7_

- [x] 16. 实现 AIDR / AI 安全服务域（aidr）
  - [x] 16.1 实现 AI 应用清单与访问日志查询
    - 实现 `listAiApps(tenantId)`：租户存在返回列表（无应用返回空列表）；租户无效/为空拒绝
    - 实现 `queryAccessLogs(filter)`：默认每页20/最大100、页码从1开始返回 `LogPage`；参数非法拒绝
    - _Requirements: 10.1, 10.2, 10.3, 10.4_

  - [x] 16.2 实现语义检索
    - 实现 `semanticSearch(prompt, topK)`：topK 1-100，按相似度降序返回 ≤topK 的 `VectorHit[]`（Milvus），无命中返回空列表；查询文本空或 topK 越界拒绝
    - _Requirements: 10.5, 10.6_

  - [x]* 16.3 编写 AIDR 单元测试
    - 测试无效租户、日志分页越界、topK 越界、空查询等分支
    - _Requirements: 10.2, 10.4, 10.6_

- [x] 17. 实现合规/报表服务域（compliance）
  - [x] 17.1 实现合规仪表盘指标聚合
    - 实现基于 ClickHouse 聚合的合规指标查询，3秒内返回；聚合数据不可用或失败时返回错误且不返回不完整指标
    - _Requirements: 11.1, 11.2_

  - [x] 17.2 实现报表生成与导出
    - 实现报表生成（60秒内）并将导出文件存入 Object_Store；生成或导出失败时终止、不保留部分文件并返回错误
    - _Requirements: 11.3, 11.4, 11.5_

  - [x]* 17.3 编写合规服务单元测试
    - 测试聚合失败、报表导出失败回滚等分支
    - _Requirements: 11.2, 11.5_

- [x] 18. 实现平台管理域（platform / RBAC / MFA）
  - [x] 18.1 实现租户与角色管理
    - 实现 `createTenant(tenantSpec)`：名称1-128字符校验、唯一性校验，返回 `TenantId`；缺字段/越界/重名拒绝
    - 实现 `assignRole(userId, roleId, scope)`：用户/角色/范围存在且未重复分配时持久化；否则拒绝
    - _Requirements: 12.1, 12.2, 12.3, 12.4_

  - [x] 18.2 实现 MFA 校验与失败锁定
    - 实现 `verifyMfa(userId, code)`：有效期300秒内匹配返回成功 `AuthResult`；错误或过期返回失败并失败计数+1
    - 同一会话连续失败达5次锁定300秒，锁定期返回已锁定失败结果
    - _Requirements: 12.5, 12.6, 12.7_

  - [x] 18.3 实现操作审计日志查询
    - 实现 `getAuditLog(tenantId, filter)`：过滤+分页（页码≥1、每页1-100默认20），5秒内返回含总数的 `AuditLogPage`；无匹配返回空列表且总数0
    - _Requirements: 12.8, 12.9_

  - [x]* 18.4 编写平台管理单元测试
    - 测试重名租户、无效角色分配、MFA 过期/锁定、审计空结果等分支
    - _Requirements: 12.2, 12.4, 12.6, 12.7, 12.9_

- [x] 19. 检查点 - 确保调查、AIDR、合规与平台管理测试通过
  - Ensure all tests pass, ask the user if questions arise.

- [x] 20. 实现多租户隔离横切能力
  - [x] 20.1 实现越权访问拦截与安全审计告警
    - 在数据访问层拦截跨租户访问，拒绝并返回越权错误，1秒内生成含请求/目标 tenantId、请求标识与时间戳的安全审计告警
    - _Requirements: 13.2_

  - [x] 实现全链路 tenantId 贯穿与写入校验
    - 将 `tenantId` 贯穿 Kafka 分区、检索索引、时序分区、图空间与对象存储前缀；写入/发布缺失 tenantId 时拒绝并保持已有数据不变
    - _Requirements: 13.4, 13.5_

  - [x]* 20.3 编写越权与写入校验单元测试
    - 测试越权拦截告警生成、缺失 tenantId 写入拒绝等分支
    - _Requirements: 13.2, 13.5_

- [x] 21. 实现数据保留与冷热分层
  - [x] 实现保留清理调度
    - 实现按租户 `Data_Retention_Days`（1-3650）的到期清理任务，达到留存时长后24小时清理窗口内清理；未配置时应用平台默认策略
    - _Requirements: 16.1, 16.2, 16.6_

  - [x] 实现冷热分层迁移与失败重试
    - 实现热→温（超 Hot_Tier_Days）、温→冷（超 Warm_Tier_Days 且 > Hot_Tier_Days）迁移；迁移/清理失败时保留当前层、记录错误并24小时内最多重试3次
    - _Requirements: 16.3, 16.4, 16.5_

  - [x]* 21.3 编写数据保留合规属性测试
    - **Property 7: 数据保留合规**
    - **Validates: Requirements 16.1**

- [x] 22. 实现安全传输与加密
  - [x] 实现 TLS 传输加密与握手校验
    - 配置服务间/客户端连接强制 TLS 1.2+；协商版本低于1.2或握手失败时拒绝连接并返回传输安全校验失败错误
    - _Requirements: 17.1, 17.2_

  - [x] 实现静态加密与密钥管理集成
    - 对存储层与对象存储落地数据启用静态加密；加密失败时中止写入不落地明文并返回错误
    - 通过 Vault/KMS 管理密钥、禁止明文持久化；KMS 不可用或获取失败时拒绝相关加解密并保持数据不变
    - _Requirements: 17.3, 17.4, 17.5, 17.6_

  - [x]* 编写加密与密钥管理单元测试
    - 测试 TLS 降级拒绝、加密失败中止、KMS 不可用拒绝等分支
    - _Requirements: 17.2, 17.4, 17.6_

- [x] 23. 实现容错与恢复
  - [x] 实现 Flink 检查点与恢复
    - 配置正常运行时每≤30秒生成一次 checkpoint；作业失败60秒内从最近检查点恢复并保证 exactly-once；60秒内无法恢复时保留检查点数据并告警
    - _Requirements: 18.1, 18.2, 18.3_

  - [x] 实现健康检查、熔断与实例摘除
    - 实现依赖健康检查（间隔10s、超时5s），连续3次失败判定不健康并熔断降级；不健康实例10秒内从服务列表摘除
    - _Requirements: 18.4, 18.5_

  - [x] 实现检测与存储路径解耦
    - 保证存储路径故障时实时检测持续可用，端到端检测延迟相对基线增加不超过20%
    - _Requirements: 18.6_

  - [x]* 编写容错单元/集成测试
    - 测试检查点恢复、熔断摘除、存储故障下检测可用等分支
    - _Requirements: 18.1, 18.4, 18.6_

- [x] 24. 集成与端到端装配
  - [x] 通过 API 网关装配各服务域路由与租户识别
    - 配置 APISIX/网关路由、统一认证、限流与多租户路由，将 12 个服务域接入统一入口
    - _Requirements: 1.1, 13.1_

  - [x] 装配端到端事件流（采集→Kafka→Flink→存储→查询）
    - 将 Ingest → Kafka → Stream Processor → 存储 → 查询/响应 全链路接线，接通告警到 SOAR 触发
    - _Requirements: 14.1, 14.2, 5.5, 8.1_

  - [x]* 编写端到端集成测试
    - 使用 Testcontainers 拉起 Kafka/PostgreSQL/OpenSearch/ClickHouse/Redis，验证采集到查询全链路与多租户隔离
    - _Requirements: 1.1, 13.1, 14.1_

- [x] 25. 最终检查点 - 确保全部测试通过
  - Ensure all tests pass, ask the user if questions arise.

## Notes

- 标记 `*` 的子任务为可选（单元/属性/集成测试），可为加速 MVP 跳过，但建议实现以保证正确性。
- 每个任务都引用了具体的需求条款以保证可追溯性。
- 检查点任务用于分阶段增量验证。
- 属性测试（Property 1–7）直接对应设计文档"正确性属性"，紧邻其实现任务放置以尽早发现问题。
- 单元测试验证具体示例与边界/错误分支，与属性测试互补。

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1.1"] },
    { "id": 1, "tasks": ["1.2", "1.3"] },
    { "id": 2, "tasks": ["1.4", "2.1", "2.2", "2.3", "3.1"] },
    { "id": 3, "tasks": ["2.4", "3.2", "3.3", "3.4"] },
    { "id": 4, "tasks": ["5.1", "5.2", "6.1", "7.1", "8.1"] },
    { "id": 5, "tasks": ["5.3", "5.4", "6.2", "7.2", "8.2", "8.3"] },
    { "id": 6, "tasks": ["6.3", "7.3", "8.4", "10.1", "11.1", "12.1", "13.1"] },
    { "id": 7, "tasks": ["10.2", "11.2", "12.2", "13.2", "15.1", "16.1", "17.1", "18.1"] },
    { "id": 8, "tasks": ["11.3", "12.3", "13.3", "15.2", "15.3", "16.2", "17.2", "18.2"] },
    { "id": 9, "tasks": ["13.4", "15.4", "16.3", "17.3", "18.3", "20.1"] },
    { "id": 10, "tasks": ["15.5", "15.6", "20.2", "21.1", "22.1", "23.1"] },
    { "id": 11, "tasks": ["20.3", "21.2", "22.2", "23.2", "23.3"] },
    { "id": 12, "tasks": ["21.3", "22.3", "23.4", "24.1"] },
    { "id": 13, "tasks": ["24.2"] },
    { "id": 14, "tasks": ["24.3"] }
  ]
}
```
