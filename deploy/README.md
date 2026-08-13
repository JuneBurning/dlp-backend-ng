# DLP 安全运营平台 —— 部署目录(开箱即用)

> ✅ **真实接线状态**:后端代码已实现全部 9 类中间件适配器(gated,内存兜底)。本目录的部署件让
> 15 个微服务**实际连接真实中间件**(PostgreSQL/Redis/Kafka/OpenSearch/ClickHouse/NebulaGraph/MinIO/Milvus/Temporal),
> 非内存兜底。Docker 一条命令 / K8s 一个 kind 脚本即可拉起。

## 目录结构
```
deploy/
├── docker/                          # Docker / docker-compose 部署
│   ├── Dockerfile                   # 通用多阶段镜像(参数化 SERVICE/PORT, 显式 repackage)
│   ├── .env                         # 9 类中间件账密/端口
│   ├── docker-compose.yml           # 顶层(定义共享网络 + include 两个子 compose, 一把全起)
│   ├── docker-compose.middleware.yml# 9 类中间件全量栈 + Nebula ADD-HOSTS init
│   ├── docker-compose.services.yml # 15 微服务 + 网关(env 矩阵翻转 provider 到 real)
│   ├── up.sh                        # 一键: build → up → 等 gateway 就绪 → 打印速查表
│   ├── down.sh                      # 停止 / 清卷
│   └── README.md
└── k8s/                             # Kubernetes 原生 YAML(kind 一键)
    ├── 00-namespace.yaml            # dlp-mw / dlp-svc 两个命名空间
    ├── middleware/  (9 个文件)      # 10-postgres ... 18-temporal, 含 Nebula init Job
    ├── services/    (00-config + 15 manifest + gen 脚本)
    ├── bootstrap-kind.sh            # 一键: 建 kind → build → load → apply → 等就绪
    ├── down.sh                      # 删资源 / 删集群
    └── README.md
```

## 两条 OOTB 路径

### A. Docker(单机最快)
```bash
# 在仓库根目录:
bash deploy/docker/up.sh          # build 15 镜像 + 起中间件 + 起服务 + 健康检查
# 访问: http://localhost:8095
# 停: bash deploy/docker/down.sh
```

### B. Kubernetes(kind)
```bash
# 在仓库根目录:
bash deploy/k8s/bootstrap-kind.sh  # 建 kind 集群 + build + load + apply + 等就绪
# 访问: http://localhost:30095  (kind 已映射 NodePort)
# 停: bash deploy/k8s/down.sh
```

## 中间件清单(9 类,代码实际调用)
| # | 中间件 | 选型 | Docker 端口 | K8s Service |
|---|---|---|---|---|
| 1 | 关系型 | PostgreSQL 16 | 5432 | postgres.dlp-mw |
| 2 | 缓存 | Redis 7 | 6379 | redis.dlp-mw |
| 3 | 消息总线 | Kafka 3.7 (KRaft) | 9092 | kafka.dlp-mw |
| 4 | 检索/日志 | OpenSearch 2.13 | 9200 | opensearch.dlp-mw |
| 5 | 时序/OLAP | ClickHouse 24.3 | 8123/9000 | clickhouse.dlp-mw |
| 6 | 图数据库 | NebulaGraph 3.8 | 9669 | nebula-graphd.dlp-mw |
| 7 | 对象存储 | MinIO | 9100→9000 / 9101→9001 | minio.dlp-mw |
| 8 | 向量库 | Milvus 2.4 | 19530 | milvus.dlp-mw |
| 9 | 工作流 | Temporal 1.23(用 pg) | 7233 / 8188→8088 | temporal.dlp-mw |

> 不含 Nacos/APISIX/Flink/可观测栈 —— 代码不调用,不臃肿起。如需可观测,自行加 actuator + Prometheus。

## 资源要求
- Docker:~12 GB RAM,~18 容器(中间件 11 + 服务 15 - 共享 PG/Redis 等)。
- kind:~14 GB RAM(含 kind 节点开销)。
- 首次构建 15 镜像约 10~15 分钟(Maven 全量 reactor),后续命中缓存很快。

## 微服务端口(8081–8095)
| 端口 | 服务 | | 端口 | 服务 |
|---|---|---|---|---|
| 8081 | ingest-gateway | | 8089 | soar-service |
| 8082 | policy-service | | 8090 | investigation-service |
| 8083 | stream-processor | | 8091 | aidr-service |
| 8084 | audit-service | | 8092 | compliance-service |
| 8085 | dlp-center | | 8093 | platform-service |
| 8086 | xdr-service | | 8094 | retention-service |
| 8087 | ueba-service | | 8095 | **gateway-service(统一入口)** |
| 8088 | zero-trust-service | | | |

## 真实接线原理(不改业务代码)
- 各服务 `application.yml` 已用 `${DLP_*}` / `${SPRING_*}` 占位符,默认指向 localhost;
  部署件通过环境变量把 host 改成中间件容器/Service DNS、把 `dlp.*.provider` 从 inmem 翻到 real。
- 详见 `docker/docker-compose.services.yml` 的 `x-mw-env` 锚点 与 `k8s/services/00-config.yaml`。

## 生产改造点(本目录为联调测试形态)
1. 密码:全部明文(见 `.env` / `00-config.yaml` Secret),生产换 Sealed Secrets / Vault。
2. 存储:K8s 用 PVC(默认 StorageClass),Docker 用 named volume;非 HA(单副本)。
3. 副本:中间件/服务均单副本;生产 Kafka/CH/OS/Nebula 需 StatefulSet 多副本。
4. 前端:本仓库无前端代码,前端另行部署,指向 gateway 8095/30095。
