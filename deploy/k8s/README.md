# DLP 平台 Kubernetes 部署(kind 一键,开箱即用)

> ✅ 真实接线:服务 `envFrom` 共享 ConfigMap + Secret,连接 dlp-mw 命名空间里 9 类真实中间件,非内存兜底。

## 一键启动(推荐)
```bash
# 在仓库根目录:
bash deploy/k8s/bootstrap-kind.sh
```
脚本自动:校验 → 建 kind 集群(映射 NodePort 30095)→ build 15 镜像 → `kind load` →
`kubectl apply` namespace/middleware(等就绪)→ apply services(等就绪)→ 打印访问信息。
访问 API 网关:**http://localhost:30095**

## 手动步骤(了解流程)
```bash
# 1) 建 kind 集群(映射 NodePort)
kind create cluster --name dlp --config - <<'EOF'
kind: Cluster
apiVersion: kind.x-k8s.io/v1alpha4
nodes:
- role: control-plane
  extraPortMappings:
  - containerPort: 30095
    hostPort: 30095
    protocol: TCP
EOF

# 2) 构建并加载 15 镜像(在仓库根)
for s in ingest-gateway policy-service stream-processor audit-service dlp-center \
         xdr-service ueba-service zero-trust-service soar-service investigation-service \
         aidr-service compliance-service platform-service retention-service gateway-service; do
  docker build -t dlp/${s}:0.1.0 -f deploy/docker/Dockerfile --build-arg SERVICE=${s} .
  kind load docker-image dlp/${s}:0.1.0 --name dlp
done

# 3) 部署中间件
kubectl apply -f deploy/k8s/00-namespace.yaml
kubectl apply -f deploy/k8s/middleware/
kubectl -n dlp-mw get pods            # 等全 Running(nebula-init Job 会 Completed)

# 4) 部署微服务
kubectl apply -f deploy/k8s/services/00-config.yaml
kubectl apply -f deploy/k8s/services/
kubectl -n dlp-svc get pods
```

## 目录结构
```
k8s/
├── 00-namespace.yaml              # dlp-mw / dlp-svc
├── middleware/
│   ├── 10-postgres.yaml           # PostgreSQL 16
│   ├── 11-redis.yaml              # Redis 7
│   ├── 12-kafka.yaml              # Kafka 3.7 KRaft
│   ├── 13-clickhouse.yaml         # ClickHouse 24.3
│   ├── 14-opensearch.yaml         # OpenSearch 2.13
│   ├── 15-nebula.yaml             # Nebula 3.8(meta+storage+graph + init Job: ADD HOSTS/CREATE SPACE)
│   ├── 16-minio.yaml              # MinIO
│   ├── 17-milvus.yaml             # Milvus 2.4 + etcd + 内部 minio
│   └── 18-temporal.yaml           # Temporal 1.23(连 postgres, 自建 temporal/temporal_visibility 库)
├── services/
│   ├── 00-config.yaml             # ConfigMap(连接变量+provider翻转)+ dlp-mw-secret + dlp-jwt-secret
│   ├── 10-<service>.yaml × 15     # 每服务 Deployment+Service, envFrom 三源
│   └── gen-services.sh            # 重新生成 15 manifest 的脚本
├── bootstrap-kind.sh              # 一键脚本
└── down.sh                        # 删资源 / 删集群
```

## 访问入口
- **NodePort 网关**:`http://localhost:30095`(kind 已映射)
- 端口转发(备选):`kubectl -n dlp-svc port-forward svc/gateway-service 8095:8095`
- 登录:`POST http://localhost:30095/api/auth/login`(admin / 初始强口令见 platform-service DataInitializer)

## 中间件控制台(port-forward)
| 中间件 | 命令 | 账号 |
|---|---|---|
| MinIO Console | `kubectl -n dlp-mw port-forward svc/minio 9101:9001` | dlp_minio / dlp@MinIO2026 |
| OpenSearch | `kubectl -n dlp-mw port-forward svc/opensearch 9200:9200` | admin / DlpAdmin@2026 |
| Temporal UI | `kubectl -n dlp-mw port-forward svc/temporal 8188:8088` | — |
| PostgreSQL | `kubectl -n dlp-mw port-forward svc/postgres 5432:5432` | dlp / dlp@2026 |
| Nebula | `kubectl -n dlp-mw port-forward svc/nebula-graphd 9669:9669` | root / nebula |

## 配置机制(真连中间件)
- `services/00-config.yaml` 的 ConfigMap `dlp-app-config` 装全量连接变量(DLP_PG_URL、DLP_OPENSEARCH_HOST、…、SPRING_KAFKA_BOOTSTRAP_SERVERS、SPRING_DATA_REDIS_*)
  **与** 全部 provider 翻转开关(DLP_SEARCH_PROVIDER=opensearch、DLP_OBJECT_PROVIDER=minio、DLP_BUS_PROVIDER=kafka、DLP_SOAR_ENGINE_PROVIDER=temporal …)。
- Secret `dlp-mw-secret`(中间件密码)+ `dlp-jwt-secret`(JWT)。
- 每个服务 Deployment `envFrom` 三个源,只读自己 `application.yml` 里定义的变量,多挂无害。
- gateway 额外设 `SPRING_PROFILES_ACTIVE=k8s` 加载 `application-k8s.yml`(Service DNS 路由 + redis.dlp-mw)。

## 验证真连中间件
```bash
kubectl -n dlp-mw get pods                                   # 9 类中间件 Running
kubectl -n dlp-svc get pods                                  # 15 服务 Running
kubectl -n dlp-svc logs deploy/dlp-center | grep -iE 'opensearch|nebula|minio|clickhouse'  # 连接成功日志
kubectl -n dlp-mw exec deploy/postgres -- psql -U dlp -d dlp_platform -c '\dt'             # JPA 建表
```

## 清理
```bash
bash deploy/k8s/down.sh           # 删部署资源, 保留 kind 集群
bash deploy/k8s/down.sh cluster   # 连 kind 集群一起删
```

## 说明 / 注意
1. **存储**:状态型中间件用 PVC(默认 StorageClass);kind 自带 standard StorageClass。测试集群若无 StorageClass 需先配。
2. **副本数**:均为单副本,适合联调;生产需 StatefulSet 多副本。
3. **密码**:明文写在 Secret(测试用);生产换 Sealed Secrets / Vault。
4. **镜像**:本地 build + `kind load`,无需 registry。云上集群需 push 到镜像仓库并改 manifest 的 `image: dlp/<svc>:0.1.0` 为 `<registry>/dlp/<svc>:0.1.0`。
5. **可观测**:本目录不含 Prometheus/Grafana(代码未引 actuator)。如需,先给服务加 `spring-boot-starter-actuator` + `micrometer-prometheus`,再加 scrape 配置。
