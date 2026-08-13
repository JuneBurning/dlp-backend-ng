# DLP 平台 Docker 部署(开箱即用)

> ✅ 真实接线:服务通过环境变量连接 dlp-mw 网络里的 9 类真实中间件,非内存兜底。

## 一键启动(推荐)
```bash
# 在仓库根目录:
bash deploy/docker/up.sh
```
脚本自动:校验 → build 15 镜像 → `compose up`(中间件 healthy 后再起服务)→ 等 gateway 就绪 → 打印速查表。
访问 API 网关:**http://localhost:8095**

## 手动 compose 命令
```bash
cd deploy/docker
docker compose -f docker-compose.yml build       # 构建全部镜像
docker compose -f docker-compose.yml up -d       # 一把全起(中间件 + 服务)
docker compose -f docker-compose.yml ps
docker compose -f docker-compose.yml logs -f gateway-service
docker compose -f docker-compose.yml down              # 停, 保留卷
docker compose -f docker-compose.yml down -v          # 连卷删(数据全丢)
```
> 顶层 `docker-compose.yml` 用 `include:` 合并两个子 compose,并定义共享网络 `dlp-mw`/`dlp-svc`。
> **子 compose 文件不要单独 `up`**(网络与跨文件 depends_on 只在顶层合并时生效)。

## 文件说明
| 文件 | 作用 |
|---|---|
| `Dockerfile` | 通用多阶段镜像(Maven 3.9 + Temurin 17),`--build-arg SERVICE=... PORT=...`,显式 `spring-boot:repackage` |
| `.env` | 9 类中间件账密/端口(生产改强密码) |
| `docker-compose.middleware.yml` | 9 类中间件全量栈,带 healthcheck + Nebula `ADD HOSTS` 一次性 init |
| `docker-compose.services.yml` | 15 服务,`x-mw-env` 锚点装全量连接变量,各服务追加 provider 翻转变量 |
| `docker-compose.yml` | 顶层:定义网络 + include 两子文件 |
| `up.sh` / `down.sh` | 一键启动/停止脚本 |

## 中间件端口/账密速查
| 中间件 | 宿主端口 | 账号(默认 .env) |
|---|---|---|
| PostgreSQL | 5432 | dlp / dlp@2026 |
| Redis | 6379 | 密码 dlpRedis2026 |
| Kafka | 9092 | — |
| OpenSearch | 9200 | admin / DlpAdmin@2026(https) |
| ClickHouse | 8123(http)/9000(tcp) | default / 空 |
| NebulaGraph | 9669 | root / nebula(space=dlp_graph) |
| MinIO Console | 9101 | dlp_minio / dlp@MinIO2026(API 9100) |
| Milvus | 19530 | — |
| Temporal UI | 8188 | — |

## 服务→中间件翻转说明
各服务 `application.yml` 的 `dlp.*.provider` 默认多为 `inmem`(便于无中间件单测),`docker-compose.services.yml` 用环境变量翻到 real:

| 服务 | 翻转(由 `x-mw-env` + 各服务 env 完成) |
|---|---|
| dlp-center / xdr / ueba | 默认已 real,仅注入连接变量(DLP_OPENSEARCH_HOST 等) |
| audit / investigation / aidr / retention | DLP_SEARCH_PROVIDER=opensearch, DLP_OBJECT_PROVIDER=minio, … |
| compliance | DLP_COMPLIANCE_METRIC_STORE=clickhouse, DLP_OBJECT_PROVIDER=minio |
| policy / zero-trust / soar | SPRING_DATASOURCE_*(覆盖硬编码 H2 → PG)+ 各自 store/engine/idempotency provider |
| etl / retention | DLP_*_STORE=jpa + PG |
| 全部事件总线 | DLP_BUS_PROVIDER=kafka(跨容器消息生效) |
| gateway | SPRING_PROFILES_ACTIVE=docker(加载 application-docker.yml 路由 + redis) |

## 验证真连中间件
```bash
docker logs dlp-dlp-center 2>&1 | grep -iE 'opensearch|nebula|minio|clickhouse'   # 应见连接成功, 非降级
docker exec dlp-postgres psql -U dlp -d dlp_platform -c '\dt'                     # JPA 建表存在
curl -sS http://localhost:8095/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"<强口令>"}'                                   # 期望 200 + token
```

## 常见问题
- **OpenSearch 起不来 / memlock**:宿主 `ulimit -n` 太低或未授权 memory_lock。Docker Desktop 一般 OK;Linux 宿主需 `sysctl -w vm.max_map_count=262144`。
- **Nebula storaged 不上线**:`nebula-init` 一次性容器负责 `ADD HOSTS`,看其日志 `docker logs dlp-nebula-init`。
- **Milvus 启动慢**:约 30~60s,healthcheck 30s 间隔,耐心等。
- **首次 build 慢**:15 服务各跑全量 Maven reactor,约 10~15 分钟;`SKIP_BUILD=1` 可跳过(镜像已构建)。
