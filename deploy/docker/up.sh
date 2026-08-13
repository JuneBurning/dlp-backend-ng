#!/usr/bin/env bash
# =============================================================================
# DLP 平台 Docker 一键启动脚本(全量真实接线)
# 流程: 校验 → build 15 服务镜像 → 顶层 compose up(中间件+服务, depends_on 自动排序)
#       → 等 gateway 就绪 → 打印速查表
# 用法(在仓库根目录执行): bash deploy/docker/up.sh
# 可选环境变量:
#   SKIP_BUILD=1   跳过镜像构建(已构建过)
# =============================================================================
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE="docker compose -f ${HERE}/docker-compose.yml"
ROOT="$(cd "${HERE}/../../" && pwd)"

c_red() { printf '\033[31m%s\033[0m' "$1"; }
c_grn() { printf '\033[32m%s\033[0m' "$1"; }
c_yel() { printf '\033[33m%s\033[0m' "$1"; }
c_cyn() { printf '\033[36m%s\033[0m' "$1"; }
log() { printf '\n\033[36m►\033[0m %s\n' "$*"; }

# ---- 1. 校验 ----
command -v docker >/dev/null || { echo "$(c_red '✗ docker 未安装')" >&2; exit 1; }
docker compose version >/dev/null 2>&1 || { echo "$(c_red '✗ docker compose v2 未安装')" >&2; exit 1; }
cd "${ROOT}"

# ---- 2. 构建镜像 ----
if [ "${SKIP_BUILD:-0}" != "1" ]; then
  log "构建 15 个微服务镜像(首次约 10~15 分钟, 后续命中缓存很快)..."
  ${COMPOSE} build
else
  log "跳过构建(SKIP_BUILD=1)"
fi

# ---- 3. 一把全起(中间件 + 服务; depends_on 保证服务在中间件 healthy 后启动)----
log "拉起中间件 + 15 微服务(顶层 compose include 合并)..."
${COMPOSE} up -d

# ---- 4. 等 gateway 8095 就绪 ----
log "等待 gateway-service(8095)就绪..."
ready=0
for _ in $(seq 1 90); do
  if (exec 3<>/dev/tcp/127.0.0.1/8095) 2>/dev/null; then exec 3>&-; ready=1; break; fi
  sleep 5
done
if [ "${ready}" -ne 1 ]; then
  echo "$(c_yel '⚠ gateway 90s 内未就绪, 可能仍在启动; 用下列命令看日志:')"
  echo "  ${COMPOSE} logs -f gateway-service"
else
  log "$(c_grn '✓ gateway 已就绪')"
fi

# ---- 5. 速查表 ----
echo
printf '%s\n' "$(c_grn '✓ DLP 平台已启动(全量真实接线)')"
echo
cat <<EOF
$(c_cyn '—— 访问入口 ——')
  API 网关:        http://localhost:8095
  登录(POST):      http://localhost:8095/api/auth/login  (admin / 初始强口令见 platform-service DataInitializer)

$(c_cyn '—— 微服务端口(8081–8095)——')
  ingest-gateway:8081 policy-service:8082 stream-processor:8083 audit-service:8084
  dlp-center:8085   xdr-service:8086      ueba-service:8087       zero-trust-service:8088
  soar-service:8089 investigation-service:8090 aidr-service:8091 compliance-service:8092
  platform-service:8093 retention-service:8094 gateway-service:8095

$(c_cyn '—— 中间件控制台 ——')
  PostgreSQL:     localhost:5432        (dlp / dlp@2026)
  Redis:          localhost:6379        (密码 dlpRedis2026)
  Kafka:          localhost:9092
  OpenSearch:     https://localhost:9200 (admin / DlpAdmin@2026)
  ClickHouse:     http://localhost:8123  (default / 空)
  NebulaGraph:    localhost:9669         (root / nebula, space=dlp_graph)
  MinIO Console:  http://localhost:9101  (dlp_minio / dlp@MinIO2026)
  Milvus:         localhost:19530
  Temporal UI:    http://localhost:8188

$(c_cyn '—— 常用命令 ——')
  看日志:   ${COMPOSE} logs -f gateway-service
  看状态:   ${COMPOSE} ps
  停止:     bash ${HERE}/down.sh          (保留数据卷)
  清空:     bash ${HERE}/down.sh -v        (连数据卷一起删, 慎用)
EOF
