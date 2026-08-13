# Requirements Document

## Introduction

本需求文档基于已批准的《安全运营平台后端架构设计文档》（security-platform-backend design.md）反推并正式化。目标是将设计中确定的系统架构、12 个业务服务域、事件驱动数据流、多模存储策略与非功能性考量，转化为符合 EARS 规范、可验证、可追溯的功能与非功能需求，供后续详细设计与实现使用。

平台是一套融合 DLP（数据防泄漏）、XDR（扩展检测响应）、UEBA（用户实体行为分析）、SOAR（安全编排自动化响应）、零信任与合规审计的一体化安全运营后端。核心特征为：海量多通道遥测摄取、实时流式检测、图谱与行为基线分析、统一检索与调查取证、编排响应，以及强多租户隔离与合规审计。

本文档中所有需求围绕后端系统行为定义，聚焦"系统应做什么"（What），实现方式（How）由设计文档承载。

## Glossary

- **Platform_Backend**: 安全运营平台后端整体系统。
- **Ingest_Gateway**: 数据采集与接入服务域，接收多通道遥测、完成鉴权/限流/归一化并写入事件总线。
- **Policy_Service**: 策略引擎服务域，负责策略创建、模拟、发布与热更新。
- **Audit_Service**: 六大通道（设备、邮件、文件、IM、网络、屏幕）审计事件查询与导出服务域。
- **Dlp_Service**: DLP 核心服务域，负责事件中心、处置、调查、分级分类、数据血缘、敏感数据扫描、风险打分。
- **Xdr_Service**: XDR 检测服务域，负责告警查询与关联成事件。
- **Ueba_Service**: UEBA 行为分析服务域，负责实体画像、关系图谱、同类群组与风险打分。
- **Zero_Trust_Service**: 零信任服务域，负责持续信任评估与策略执行。
- **Soar_Service**: SOAR 编排响应服务域，负责 playbook 触发、动作执行、任务状态与集成。
- **Investigation_Service**: 调查/狩猎服务域，负责统一搜索、IOC 狩猎与证据收集。
- **Aidr_Service**: AI 安全服务域，负责 AI 应用清单、访问日志与语义检索。
- **Compliance_Service**: 合规/报表服务域，负责合规仪表盘、报表与指标聚合。
- **Platform_Service**: 平台管理域，负责多租户、RBAC、MFA、资产与审计日志。
- **Stream_Processor**: 实时流处理引擎（Flink），执行解析、富化、策略匹配、打分与基线计算。
- **Event_Bus**: 事件总线（Kafka），解耦采集与处理的中央消息通道。
- **Object_Store**: 对象存储，用于证据、录屏、附件等大文件，支持 WORM 锁。
- **Telemetry_Event**: 归一化遥测事件（ECS 风格），带 eventId 与 tenantId。
- **Alert**: 检测产生的告警记录。
- **Incident**: 由一个或多个告警关联而成的事件。
- **Playbook_Run**: 一次 SOAR playbook 的执行实例。
- **Tenant**: 租户，具有隔离模式与数据保留天数属性。
- **Tenant_Context**: 请求上下文中携带的租户身份（tenantId）。
- **Data_Retention_Days**: 租户配置的数据保留天数。
- **WORM**: Write Once Read Many 对象锁定，保证数据不可篡改。

## Requirements

### Requirement 1: 多通道遥测摄取

**User Story:** As a 安全平台运维者, I want 接入网关可靠接收多通道遥测数据, so that 终端、网络、邮件、IM、云等来源的安全事件能进入检测链路。

#### Acceptance Criteria

1. WHEN Ingest_Gateway 接收到一个通道（device、email、file、im、network、screen、cloud、ai 之一）且事件数不超过 10,000、体积不超过 10 MB 的合法遥测批次, THE Ingest_Gateway SHALL 在 2 秒内对该批次完成鉴权、按统一事件模式映射字段并对非必填字段补空值后写入 Event_Bus 对应通道 Topic
2. IF 遥测批次的事件数超过 10,000 或体积超过 10 MB, THEN THE Ingest_Gateway SHALL 拒绝该批次、不写入 Event_Bus，并返回指示批次超限的错误
3. WHEN Ingest_Gateway 成功将遥测批次写入 Event_Bus, THE Ingest_Gateway SHALL 向上报方返回包含成功接收事件计数与批次标识的确认应答（IngestAck）
4. IF 遥测批次携带无效或未通过鉴权的凭据, THEN THE Ingest_Gateway SHALL 拒绝该批次、不写入 Event_Bus，并返回鉴权失败错误
5. WHEN 一个终端 Agent 发起携带必填元数据（Agent 标识、主机标识、平台类型、版本）的注册请求, THE Ingest_Gateway SHALL 记录 Agent 元数据并返回有效期不超过 24 小时的 Agent 访问令牌
6. IF Agent 注册请求缺失任一必填元数据字段, THEN THE Ingest_Gateway SHALL 拒绝注册并返回指示缺失字段的错误
7. WHEN 一个持有有效令牌的已注册 Agent 发送心跳, THE Ingest_Gateway SHALL 在 2 秒内返回该 Agent 当前适用的采集与策略配置及其配置版本标识
8. WHILE 某租户上报速率超过其配置的限流阈值, THE Ingest_Gateway SHALL 对超额请求施加限流并返回包含建议重试等待时长的限流响应

### Requirement 2: 策略引擎管理

**User Story:** As a 安全策略管理员, I want 创建、模拟并发布六大通道策略, so that 检测引擎能按最新策略进行匹配与打分。

#### Acceptance Criteria

1. WHEN 管理员为指定通道提交有效的策略规格（ruleSpec，序列化后不超过 1 MB）, THE Policy_Service SHALL 在 3 秒内持久化该策略、将其状态置为 draft 并返回唯一策略标识（PolicyId）
2. IF 管理员提交的策略规格（ruleSpec）未通过结构或字段校验，或超过 1 MB 大小上限, THEN THE Policy_Service SHALL 拒绝该请求、不持久化任何数据并返回指明校验失败原因的错误结果
3. WHEN 管理员对某策略执行模拟测试并提供不超过 10,000 条样本事件, THE Policy_Service SHALL 在 30 秒内回放全部样本事件并返回包含每条事件命中结果的模拟结果（SimulationResult）
4. WHEN 管理员发布一个处于 draft 或 published 状态的策略版本, THE Policy_Service SHALL 在 3 秒内将该策略变更发布到策略更新通道、将该版本状态置为 published 并返回发布确认
5. IF 管理员请求发布的策略版本处于 disabled 状态或未通过发布前校验, THEN THE Policy_Service SHALL 拒绝发布、保持该策略当前状态不变并返回指明拒绝原因的错误结果
6. WHEN 一个策略版本被发布, THE Stream_Processor SHALL 在 30 秒内加载该版本并使后续检测采用该版本（最终一致）
7. THE Policy_Service SHALL 为每个策略维护单调递增的版本号与状态（draft、published、disabled 之一）

### Requirement 3: 六大通道审计查询与导出

**User Story:** As a 安全审计员, I want 按通道与条件查询审计事件并导出, so that 我能审查设备、邮件、文件、IM、网络、屏幕通道的操作记录。

#### Acceptance Criteria

1. WHEN 审计员提交带通道（设备、邮件、文件、IM、网络、屏幕之一）、过滤条件、时间范围（起始时间早于或等于结束时间）与分页参数（页码从 1 开始，每页 1 至 100 条，默认 20 条）的查询, THE Audit_Service SHALL 在 3 秒内返回匹配的分页审计结果（AuditPage），并包含当前页数据、总记录数与总页数
2. IF 查询请求的通道值不属于六大通道之一、时间范围的起始时间晚于结束时间、或分页参数超出允许范围, THEN THE Audit_Service SHALL 拒绝该请求、不返回审计数据，并返回指示具体无效参数的错误响应
3. WHEN 审计员请求某屏幕审计事件的录屏, THE Audit_Service SHALL 返回指向 Object_Store 中录屏对象的引用
4. IF 审计员请求的屏幕审计事件不存在或其录屏对象在 Object_Store 中不可用, THEN THE Audit_Service SHALL 不返回引用，并返回指示录屏不可用的错误响应
5. WHEN 审计员发起导出请求, THE Audit_Service SHALL 创建异步导出任务并返回导出任务标识（ExportJobId）
6. IF 导出请求的过滤条件匹配的记录数超过 100,000 条, THEN THE Audit_Service SHALL 不创建导出任务，并返回指示结果集超出导出上限的错误响应

### Requirement 4: DLP 事件处置与调查

**User Story:** As a DLP 分析师, I want 查询、处置并调查 DLP 事件, so that 我能对数据泄漏风险进行闭环处理。

#### Acceptance Criteria

1. WHEN 分析师按过滤条件查询 DLP 事件, THE Dlp_Service SHALL 在 3 秒内返回匹配的事件分页结果（EventPage），每页默认 20 条、最大 100 条，并包含总条数与当前页码
2. IF 分析师查询请求中的过滤条件或分页参数无效（如页码小于 1、每页条数超过 100 或时间范围起止顺序颠倒）, THEN THE Dlp_Service SHALL 拒绝该查询、不返回事件数据并返回指明无效参数的错误信息
3. WHEN 分析师查询 DLP 事件且无任何事件匹配过滤条件, THE Dlp_Service SHALL 返回事件列表为空且总条数为 0 的分页结果（EventPage）
4. WHEN 分析师对某已存在事件执行受支持的处置动作, THE Dlp_Service SHALL 更新该事件的处置状态并返回包含更新后状态的处置结果（HandleResult）
5. IF 分析师对不存在的事件标识或以不受支持的处置动作执行处置, THEN THE Dlp_Service SHALL 不更改任何事件状态并返回指明事件不存在或动作不受支持的错误信息
6. WHEN 分析师提交一批不超过 500 个事件标识与批量处置动作, THE Dlp_Service SHALL 对每个事件应用该动作并返回批量处置结果（BatchResult），其中包含成功与失败的事件数量及每个失败事件的失败原因
7. IF 分析师提交的批量事件标识数量超过 500 个, THEN THE Dlp_Service SHALL 拒绝该批量请求、不处置任何事件并返回指明超出批量上限的错误信息
8. WHEN 分析师请求某已存在事件的风险评分, THE Dlp_Service SHALL 返回该事件在 0 到 100（含边界）范围内的风险评分（RiskScore）
9. WHEN 分析师请求某已存在资产的数据血缘, THE Dlp_Service SHALL 返回该资产的血缘关系图（LineageGraph），其上下游追溯深度最多 5 层
10. IF 分析师请求风险评分或数据血缘时指定的事件或资产不存在, THEN THE Dlp_Service SHALL 不返回评分或血缘数据并返回指明目标不存在的错误信息
11. WHEN 分析师提交敏感数据扫描任务, THE Dlp_Service SHALL 执行扫描并返回扫描结果（ScanResult），其中包含扫描状态与命中的敏感数据条目数量
12. IF 分析师提交的敏感数据扫描任务目标无效或不可访问, THEN THE Dlp_Service SHALL 不启动扫描并返回指明目标无效或不可访问的错误信息

### Requirement 5: XDR 告警检测与关联

**User Story:** As a 安全检测分析师, I want 查询各域告警并将其关联成事件, so that 我能从分散告警中还原攻击场景。

#### Acceptance Criteria

1. WHEN 分析师按域（cloud、endpoint、network 之一）与过滤条件查询告警且请求参数合法, THE Xdr_Service SHALL 返回匹配的告警分页结果（AlertPage），其中页码从 1 开始、每页数量在 1 至 100 之间（缺省为 20），且包含匹配总数与当前页告警列表
2. IF 分析师查询告警时指定的域不属于 cloud、endpoint、network 之一，或分页参数超出 1 至 100 的范围, THEN THE Xdr_Service SHALL 拒绝该查询、不返回告警数据，并返回指示参数非法的错误响应
3. WHEN 分析师提交一组数量在 2 至 500 之间且均存在的告警标识进行关联, THE Xdr_Service SHALL 生成关联事件草稿（IncidentDraft），其中包含所提交的全部告警标识与草稿状态
4. IF 分析师提交的告警标识数量少于 2 或多于 500，或其中包含不存在的告警标识, THEN THE Xdr_Service SHALL 拒绝关联请求、不生成关联事件草稿，并返回指示无法关联及具体原因的错误响应
5. WHEN Stream_Processor 对同一事件（相同 eventId 与 ruleId）重复处理, THE Xdr_Service SHALL 以 eventId 与 ruleId 组合为幂等键去重，保留首次生成的告警，且不产生重复告警

### Requirement 6: UEBA 行为分析

**User Story:** As a 行为分析师, I want 查看实体画像、关系图谱、同类群组与风险评分, so that 我能识别偏离基线的异常行为。

#### Acceptance Criteria

1. WHEN 分析师请求某已存在实体的画像, THE Ueba_Service SHALL 在 3 秒内返回该实体的画像（EntityProfile）
2. WHEN 分析师请求某实体在指定深度（跳数取值范围 1 至 6）的关系图谱, THE Ueba_Service SHALL 在 5 秒内返回该实体从起始实体扩展至请求跳数的多跳关系图（Graph）
3. IF 分析师请求的关系图谱深度超出 1 至 6 的取值范围, THEN THE Ueba_Service SHALL 拒绝该请求并返回指示深度超出允许范围的错误响应，且不返回图数据
4. WHEN 分析师请求某实体的同类群组, THE Ueba_Service SHALL 在 3 秒内返回该实体的同类群组（PeerGroup）
5. WHEN 分析师请求某实体的风险评分, THE Ueba_Service SHALL 基于行为基线与风险模型在 3 秒内返回该实体取值范围为 0 至 100 的风险评分（RiskScore）
6. IF 分析师请求的实体在系统中不存在, THEN THE Ueba_Service SHALL 拒绝该请求并返回指示实体不存在的错误响应，且不返回任何画像、图谱、群组或评分数据
7. IF 关系图谱多跳查询的执行时间超过配置的超时阈值（默认 5 秒，可配置范围 1 至 30 秒）, THEN THE Ueba_Service SHALL 熔断该查询并返回已完成扩展跳数的部分子图，同时在响应中标示结果为受限深度的部分子图

### Requirement 7: 零信任持续信任评估

**User Story:** As a 零信任策略管理员, I want 对访问主体进行持续信任评估并执行策略, so that 只有满足信任条件的访问才被放行。

#### Acceptance Criteria

1. WHEN Zero_Trust_Service 收到主体对资源的访问评估请求及上下文, THE Zero_Trust_Service SHALL 在 500 毫秒内返回信任决策（TrustDecision），且该决策结果取值为"放行"、"拒绝"或"二次验证"之一
2. IF 访问评估请求缺少必需的上下文字段（主体标识、资源标识、访问来源之一）, THEN THE Zero_Trust_Service SHALL 拒绝该请求并返回指示上下文字段缺失的错误响应，且不生成信任决策
3. WHEN 一个信任决策被下发到某会话, THE Zero_Trust_Service SHALL 对该会话执行该决策并返回包含执行状态（成功或失败）的执行确认（EnforcementAck）
4. IF 被下发决策的会话不存在或已失效, THEN THE Zero_Trust_Service SHALL 不执行该决策并返回指示会话无效的执行确认（EnforcementAck）
5. WHEN 管理员请求某租户的微隔离网段列表, THE Zero_Trust_Service SHALL 返回该租户的网段列表（Segment[]），当该租户无任何网段时返回空列表

### Requirement 8: SOAR 编排响应

**User Story:** As a 安全响应工程师, I want 触发 playbook、执行动作并跟踪任务状态, so that 我能自动化编排事件响应流程。

#### Acceptance Criteria

1. WHEN 响应工程师针对某有效事件上下文触发一个已注册的 playbook, THE Soar_Service SHALL 在 3 秒内启动一次 Playbook_Run 并返回唯一任务标识（JobId）
2. IF 触发 playbook 时指定的 playbook 标识或事件上下文标识不存在或无效, THEN THE Soar_Service SHALL 拒绝该请求、不创建 Playbook_Run，并返回指示对应资源无效的错误
3. WHEN 响应工程师请求执行某动作并提供通过参数校验的参数, THE Soar_Service SHALL 在 5 秒内执行该动作并返回动作结果（ActionResult）
4. IF 执行动作请求的参数缺失必填项或不满足参数校验规则, THEN THE Soar_Service SHALL 拒绝执行该动作、不改变任何任务状态，并返回指示参数校验失败的错误
5. WHEN 响应工程师查询某存在的任务状态, THE Soar_Service SHALL 在 2 秒内返回该任务的当前状态（JobStatus），JobStatus 取值属于集合 {pending, running, completed, failed, compensated}
6. IF 响应工程师查询的任务标识（JobId）不存在, THEN THE Soar_Service SHALL 返回指示任务不存在的错误
7. WHEN 响应工程师注册一个第三方集成配置, THE Soar_Service SHALL 在 3 秒内保存该集成并返回唯一集成标识（IntegrationId）
8. THE Soar_Service SHALL 保证每个 Playbook_Run 的最终状态属于集合 {completed, failed, compensated}
9. IF 一个 playbook 动作执行失败, THEN THE Soar_Service SHALL 依据重试策略进行最多 3 次重试，每次重试之间采用指数退避（初始间隔 1 秒，倍数 2，最大间隔 30 秒）
10. IF 一个 playbook 动作在耗尽全部重试后仍失败, THEN THE Soar_Service SHALL 执行补偿事务，并将该 Playbook_Run 的最终状态置为 compensated 或 failed

### Requirement 9: 调查与威胁狩猎

**User Story:** As a 威胁狩猎分析师, I want 跨源统一搜索、按 IOC 狩猎并收集证据, so that 我能开展调查取证工作。

#### Acceptance Criteria

1. WHEN 分析师提交统一搜索查询（查询字符串长度为 1 至 1024 个字符）与时间范围（起始时间早于或等于结束时间，且跨度不超过 90 天）, THE Investigation_Service SHALL 在 5 秒内返回跨源全文检索结果（SearchResult），单次响应最多返回 1000 条记录
2. WHEN 分析师提交的统一搜索命中记录为 0 条, THE Investigation_Service SHALL 返回空的结果集（SearchResult），并标示匹配记录总数为 0
3. IF 统一搜索查询字符串为空、超过 1024 个字符，或时间范围无效（起始时间晚于结束时间或跨度超过 90 天）, THEN THE Investigation_Service SHALL 拒绝该请求、返回指示具体校验失败原因的错误响应，且不返回检索结果
4. WHEN 分析师按 IOC（IOC 类型为 IP 地址、域名、URL、文件哈希或邮箱地址之一，且符合对应格式）发起狩猎, THE Investigation_Service SHALL 在 10 秒内返回与该 IOC 关联的狩猎结果（HuntResult）
5. IF 提交的 IOC 为空、类型不受支持或格式校验失败, THEN THE Investigation_Service SHALL 拒绝该请求并返回指示具体校验失败原因的错误响应，且不执行狩猎
6. WHEN 分析师针对某已存在的案件提交包含 1 至 500 条有效证据引用的集合, THE Investigation_Service SHALL 收集并返回证据包（EvidenceBundle），其中包含全部被引用证据的条目
7. IF 目标案件不存在、证据引用集合为空、超过 500 条，或包含无法解析的引用, THEN THE Investigation_Service SHALL 拒绝该请求、返回指示具体失败原因的错误响应，且不创建或修改任何证据包

### Requirement 10: AI 安全（AIDR）

**User Story:** As a AI 安全分析师, I want 查看 AI 应用清单、访问日志并进行语义检索, so that 我能识别 AI 应用相关的数据安全风险。

#### Acceptance Criteria

1. WHEN 分析师请求某已存在租户的 AI 应用清单, THE Aidr_Service SHALL 在 2 秒内返回该租户的 AI 应用列表（AiApp[]），且当该租户无 AI 应用时返回空列表（元素数量为 0）
2. IF 分析师请求 AI 应用清单时提供的租户标识不存在或为空, THEN THE Aidr_Service SHALL 拒绝该请求并返回指示租户无效的错误响应，且不返回任何 AI 应用数据
3. WHEN 分析师按过滤条件查询 AI 访问日志且未指定分页参数, THE Aidr_Service SHALL 以默认每页 20 条、页码从第 1 页开始返回匹配的访问日志分页结果（LogPage），每页最大 100 条
4. IF 分析师查询 AI 访问日志时提供的过滤条件或分页参数无效（含每页数量小于 1 或大于 100、页码小于 1、时间范围起始时间晚于结束时间）, THEN THE Aidr_Service SHALL 拒绝该请求并返回指示参数无效的错误响应，且不返回任何日志数据
5. WHEN 分析师提交语义检索请求与返回数量 topK（取值范围 1 至 100 的整数）, THE Aidr_Service SHALL 返回按相似度降序排序的、数量不超过 topK 的向量命中结果（VectorHit[]），且当无命中结果时返回空列表（元素数量为 0）
6. IF 分析师提交的语义检索请求中查询文本为空、或 topK 小于 1、或 topK 大于 100, THEN THE Aidr_Service SHALL 拒绝该请求并返回指示参数无效的错误响应，且不返回任何向量命中结果

### Requirement 11: 合规与报表

**User Story:** As a 合规负责人, I want 查看合规仪表盘与报表, so that 我能评估平台合规状态并生成合规证据。

#### Acceptance Criteria

1. WHEN 合规负责人请求合规仪表盘数据, THE Compliance_Service SHALL 在 3 秒内基于聚合数据返回合规指标
2. IF 合规仪表盘所需的聚合数据不可用或聚合失败, THEN THE Compliance_Service SHALL 返回指示数据不可用的错误提示，且不返回部分或不完整的指标
3. WHEN 合规负责人请求生成报表, THE Compliance_Service SHALL 在 60 秒内生成报表
4. WHEN 报表生成完成, THE Compliance_Service SHALL 将导出文件存入 Object_Store
5. IF 报表生成或导出至 Object_Store 失败, THEN THE Compliance_Service SHALL 终止操作、不保留部分导出文件，并返回指示生成或存储失败的错误提示

### Requirement 12: 平台管理与访问控制

**User Story:** As a 平台管理员, I want 管理租户、角色、MFA 与审计日志, so that 平台具备多租户治理与访问控制能力。

#### Acceptance Criteria

1. WHEN 管理员提交包含必填字段（租户名称，长度 1 至 128 个字符）的有效租户规格创建租户, THE Platform_Service SHALL 在 3 秒内创建该租户并返回唯一租户标识（TenantId）
2. IF 管理员提交的租户规格缺失必填字段、字段超出长度范围或租户名称与已存在租户重复, THEN THE Platform_Service SHALL 拒绝创建、不产生任何租户记录，并返回指明具体校验失败原因的错误结果
3. WHEN 管理员将已存在的角色在指定范围内分配给已存在的用户, THE Platform_Service SHALL 持久化记录该角色分配关系并返回分配成功结果
4. IF 角色分配请求中的用户、角色或范围不存在，或该分配关系已存在, THEN THE Platform_Service SHALL 拒绝该分配、不修改现有分配关系，并返回指明具体失败原因的错误结果
5. WHEN 用户在验证码有效期（自签发起 300 秒）内提交与当前会话匹配的 MFA 验证码, THE Platform_Service SHALL 在 3 秒内校验通过并返回认证成功的认证结果（AuthResult）
6. IF 用户提交的 MFA 验证码错误或已超过 300 秒有效期, THEN THE Platform_Service SHALL 返回认证失败的认证结果（AuthResult）并将该会话的失败尝试计数加一
7. IF 同一会话连续失败尝试达到 5 次, THEN THE Platform_Service SHALL 锁定该会话的 MFA 校验 300 秒，并在锁定期内对提交的验证码返回指明已锁定的认证失败结果
8. WHEN 管理员按过滤条件（可包含时间范围、操作者、操作类型）查询审计日志并指定分页参数（页码从 1 起，每页数量 1 至 100，默认 20）, THE Platform_Service SHALL 在 5 秒内返回匹配条件的操作审计日志分页结果（AuditLogPage），其中包含匹配记录总数
9. IF 无审计日志匹配过滤条件, THEN THE Platform_Service SHALL 返回记录列表为空且匹配总数为 0 的分页结果（AuditLogPage）

### Requirement 13: 多租户隔离

**User Story:** As a 平台安全负责人, I want 全链路租户数据隔离, so that 任一租户无法访问其他租户的数据。

#### Acceptance Criteria

1. WHEN 任一服务处理携带有效 Tenant_Context 的查询请求, THE Platform_Backend SHALL 保证返回结果集中所有记录的 tenantId 等于请求上下文的 tenantId，且不返回任何 tenantId 不匹配的记录
2. IF 某请求试图访问不属于其 Tenant_Context 的数据, THEN THE Platform_Backend SHALL 拒绝该请求、返回表示越权访问被拒绝的错误响应、不返回任何目标租户数据，并在 1 秒内生成一条包含请求上下文 tenantId、目标 tenantId、请求标识与时间戳的安全审计告警记录
3. IF 查询请求缺失 Tenant_Context 或其 tenantId 为空、格式非法, THEN THE Platform_Backend SHALL 拒绝该请求、返回表示租户上下文缺失或非法的错误响应，并不返回任何数据
4. THE Platform_Backend SHALL 使每条数据实体携带非空 tenantId，并将该 tenantId 贯穿事件总线分区、检索索引、时序分区、图空间与对象存储前缀
5. IF 待写入或待发布的数据实体缺失 tenantId 或 tenantId 为空, THEN THE Platform_Backend SHALL 拒绝该写入/发布操作、返回表示 tenantId 缺失的错误响应，并保持已有数据不被修改

### Requirement 14: 遥测持久化保证

**User Story:** As a 平台数据可靠性负责人, I want 已确认的遥测事件不丢失, so that 检测与调查具备完整数据基础。

#### Acceptance Criteria

1. WHEN 一个遥测事件被 Ingest_Gateway 成功确认（ack）, THE Platform_Backend SHALL 在该确认时刻起 5 秒内将该事件持久化到至少一个目标存储（at-least-once）
2. WHILE Stream_Processor 处理检测路径事件, THE Stream_Processor SHALL 以 exactly-once 语义处理事件，使得任一具有相同事件标识的重复输入产生且仅产生 1 条检测输出（重复输入不产生额外输出）
3. IF 目标存储写入失败, THEN THE Platform_Backend SHALL 将失败事件写入死信队列，并以初始间隔 1 秒、倍增因子 2、最大间隔 60 秒的指数退避策略重试，最多重试 10 次
4. IF 失败事件在达到最大重试次数（10 次）后仍未成功落地, THEN THE Platform_Backend SHALL 将该事件保留在死信队列（不丢弃）并触发一条指示持久化失败的告警
5. THE Platform_Backend SHALL 保证已被 Ingest_Gateway 确认（ack）的遥测事件丢失数量为 0

### Requirement 15: 证据完整性

**User Story:** As a 取证调查员, I want 证据对象不可篡改且可校验, so that 证据满足取证合规要求。

#### Acceptance Criteria

1. WHEN 一个证据对象被成功存入 Object_Store, THE Investigation_Service SHALL 计算该对象的内容哈希、登记该哈希，并以 WORM 模式锁定该对象
2. WHEN 收到对某证据对象完整性的校验请求, THE Investigation_Service SHALL 在 5 秒内重新计算该对象的存储哈希、与登记哈希逐字节比对，并在两者完全一致时判定该证据为完整
3. IF 某证据对象的存储哈希与登记哈希不一致, THEN THE Investigation_Service SHALL 将该证据标记为完整性受损、保持原始登记哈希记录不被修改，并向取证调查员发出指示该证据完整性受损的告警
4. WHILE 某证据对象处于 WORM 锁定状态且未到达其配置的保留期限（默认不少于 180 天）, THE Investigation_Service SHALL 拒绝对该对象内容的任何修改或删除请求，并返回指示操作因 WORM 锁定被拒绝的错误
5. IF 证据对象存入后其内容哈希的计算或登记失败, THEN THE Investigation_Service SHALL 不将该对象标记为可用证据、保留已上传的原始数据不被删除，并返回指示哈希登记失败的错误

### Requirement 16: 数据保留与冷热分层

**User Story:** As a 数据治理负责人, I want 按租户保留策略自动分层与清理数据, so that 平台在满足合规的同时控制存储成本。

#### Acceptance Criteria

1. THE Platform_Backend SHALL 保证任一记录的留存时长不超过其所属租户配置的 Data_Retention_Days（取值范围 1 至 3650 天）
2. WHEN 某记录的留存时长达到所属租户的 Data_Retention_Days, THE Platform_Backend SHALL 在 24 小时内的清理执行窗口对该记录执行清理
3. WHEN 某记录的数据年龄超过所属租户配置的 Hot_Tier_Days, THE Platform_Backend SHALL 将该记录从热层迁移至温层
4. WHEN 某记录的数据年龄超过所属租户配置的 Warm_Tier_Days（且 Warm_Tier_Days 大于 Hot_Tier_Days）, THE Platform_Backend SHALL 将该记录从温层迁移至冷层
5. IF 某记录的分层迁移或清理操作失败, THEN THE Platform_Backend SHALL 将该记录保留在当前层、记录一条错误事件，并在 24 小时内最多重试 3 次
6. IF 某租户未配置 Data_Retention_Days、Hot_Tier_Days 或 Warm_Tier_Days, THEN THE Platform_Backend SHALL 对该租户应用平台默认保留与分层策略

### Requirement 17: 安全传输与加密

**User Story:** As a 平台安全负责人, I want 数据传输与静态存储均加密, so that 平台数据在传输与落地时受到保护。

#### Acceptance Criteria

1. WHEN 任意服务间或客户端与服务间建立连接, THE Platform_Backend SHALL 使用 TLS 1.2 或更高版本加密该连接的全部传输数据
2. IF 建立连接时协商的 TLS 版本低于 1.2 或 TLS 握手失败, THEN THE Platform_Backend SHALL 拒绝建立该连接、不传输任何业务数据，并返回指示传输安全校验失败的错误
3. THE Platform_Backend SHALL 对存储层与对象存储中的所有落地数据启用静态加密
4. IF 写入存储层或对象存储时静态加密操作失败, THEN THE Platform_Backend SHALL 中止本次写入、不落地明文数据，并返回指示加密失败的错误
5. THE Platform_Backend SHALL 通过密钥管理服务（Vault/KMS）管理全部加密密钥，且加密密钥不得以明文形式持久化在存储层或对象存储中
6. IF 密钥管理服务（Vault/KMS）不可用或密钥获取失败, THEN THE Platform_Backend SHALL 拒绝执行依赖该密钥的加密或解密操作，并返回指示密钥不可用的错误，同时保持相关数据未被修改

### Requirement 18: 容错与恢复

**User Story:** As a 平台运维者, I want 组件故障时系统可容错并自愈, so that 平台在部分故障下仍持续提供检测能力。

#### Acceptance Criteria

1. IF Stream_Processor 作业失败, THEN THE Stream_Processor SHALL 在 60 秒内从最近的检查点（checkpoint）恢复，并保证恢复后的数据处理满足精确一次（exactly-once，不丢不重）语义
2. WHILE Stream_Processor 处于正常运行状态, THE Stream_Processor SHALL 每隔不超过 30 秒生成一次检查点（checkpoint）
3. IF Stream_Processor 在故障后 60 秒内无法从最近的检查点恢复, THEN THE Platform_Backend SHALL 保留该检查点数据不被删除，并向运维者发出恢复失败告警
4. WHEN 某依赖组件在连续 3 次健康检查（检查间隔 10 秒、单次超时 5 秒）内均未成功响应, THE Platform_Backend SHALL 将该依赖组件判定为不健康并对其触发熔断降级
5. WHEN 某依赖实例被判定为不健康, THE Platform_Backend SHALL 在 10 秒内将该不健康实例从服务列表中摘除
6. WHILE 存储路径处于故障状态, THE Platform_Backend SHALL 保持检测路径与存储路径解耦，使实时检测持续可用且检测端到端延迟相对正常基线的增加不超过 20%
