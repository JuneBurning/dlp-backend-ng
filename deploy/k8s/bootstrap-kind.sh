#!/usr/bin/env bash
# =============================================================================
# DLP 平台 Kubernetes(kind)一键部署脚本 —— 全量真实接线
# 流程: 校验 → 建 kind 集群(映射 NodePort 30095)→ build 15 镜像 → kind load
#       → apply namespace/middleware(等就绪)→ apply services(等就绪)→ 打印访问信息
# 用法(在仓库根目录执行): bash deploy/k8s/bootstrap-kind.sh
# 可选环境变量:
#   SKIP_BUILD=1   跳过镜像构建(已构建过)
#   CLUSTER_NAME=dlp  kind 集群名
# =============================================================================
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "${HERE}/../../" && pwd)"
CLUSTER="${CLUSTER_NAME:-dlp}"
SVC_LIST="ingest-gateway policy-service stream-processor audit-service dlp-center xdr-service ueba-service zero-trust-service soar-service investigation-service aidr-service compliance-service platform-service retention-service gateway-service"

c_red() { printf '\033[31m%s\033[0m' "$1"; }
c_grn() { printf '\033[32m%s\033[0m' "$1"; }
c_yel() { printf '\033[33m%s\033[0m' "$1"; }
c_cyn() { printf '\033[36m%s\033[0m' "$1"; }
log() { printf '\n\033[36m►\033[0m %s\n' "$*"; }

# ---- 1. 校验 ----
command -v docker >/dev/null || { echo "$(c_red '✗ docker 未安装')" >&2; exit 1; }
command -v kind   >/dev/null || { echo "$(c_red '✗ kind 未安装 (https://kind.sigs.k8s.io)')" >&2; exit 1; }
command -v kubectl >/dev/null || { echo "$(c_red '✗ kubectl 未安装')" >&2; exit 1; }
cd "${ROOT}"

# 等待某 namespace 下所有 Pod 进入 Running/Completed
wait_pods() {
  local ns="$1" ttl="${2:-600}"
  log "等待 ${ns} 下 Pod 就绪(最长 ${ttl}s)..."
  local elapsed=0
  while [ "${elapsed}" -lt "${ttl}" ]; do
    # 取所有非 Completed 的 Pod 行; 期望全部 Running 且 READY
    notready=$(kubectl -n "${ns}" get pods --no-headers 2>/dev/null \
      | awk '{print $2" "$3}' | grep -vE '^1/1 Running|^2/2 Running|^3/3 Running|Completed' || true)
    if [ -z "${notready}" ]; then
      log "$(c_grn "✓ ${ns} Pod 就绪")"; return 0
    fi
    sleep 10; elapsed=$((elapsed+10))
  done
  echo "$(c_yel "⚠ ${ns} 部分 Pod 仍未就绪:")"; kubectl -n "${ns}" get pods
  return 1
}

# ---- 2. 建 kind 集群(映射 NodePort 30095 → 宿主 30095)----
if ! kind get clusters 2>/dev/null | grep -qw "${CLUSTER}"; then
  log "创建 kind 集群 ${CLUSTER} ..."
  kind create cluster --name "${CLUSTER}" --config - <<EOF
kind: Cluster
apiVersion: kind.x-k8s.io/v1alpha4
nodes:
- role: control-plane
  extraPortMappings:
  - containerPort: 30095
    hostPort: 30095
    protocol: TCP
EOF
else
  log "kind 集群 ${CLUSTER} 已存在, 复用"
fi
kubectl config use-context "kind-${CLUSTER}"

# ---- 3. 构建 15 镜像 ----
if [ "${SKIP_BUILD:-0}" != "1" ]; then
  log "构建 15 个微服务镜像(首次约 10~15 分钟)..."
  for s in ${SVC_LIST}; do
    log "  build dlp/${s}:0.1.0"
    docker build -q -t "dlp/${s}:0.1.0" -f "${HERE}/../docker/Dockerfile" \
        --build-arg SERVICE="${s}" .
  done
else
  log "跳过构建(SKIP_BUILD=1)"
fi

# ---- 4. 加载镜像进 kind ----
log "加载镜像进 kind 节点..."
for s in ${SVC_LIST}; do
  kind load docker-image "dlp/${s}:0.1.0" --name "${CLUSTER}"
done

# ---- 5. 部署中间件 ----
log "apply namespace + 中间件(9 类)..."
kubectl apply -f "${HERE}/00-namespace.yaml"
kubectl apply -f "${HERE}/middleware/"
# nebula-init Job 与中间件 Pod 并行; 等核心就绪
wait_pods dlp-mw 600 || true

# ---- 6. 部署微服务 ----
log "apply 微服务配置 + 15 服务..."
kubectl apply -f "${HERE}/services/00-config.yaml"
kubectl apply -f "${HERE}/services/"
wait_pods dlp-svc 600 || true

# ---- 7. 访问信息 ----
echo
printf '%s\n' "$(c_grn '✓ DLP 平台已在 kind 部署(全量真实接线)')"
cat <<EOF

$(c_cyn '—— 访问入口 ——')
  NodePort 网关:  http://localhost:30095         (kind 已映射 30095)
  端口转发(备选): kubectl -n dlp-svc port-forward svc/gateway-service 8095:8095
  登录(POST):     http://localhost:30095/api/auth/login  (admin / 初始强口令见 platform-service DataInitializer)

$(c_cyn '—— 状态查看 ——')
  kubectl -n dlp-mw get pods        # 中间件
  kubectl -n dlp-svc get pods       # 微服务
  kubectl -n dlp-svc logs deploy/dlp-center | grep -iE 'opensearch|nebula|minio|clickhouse'  # 真连中间件日志

$(c_cyn '—— 中间件控制台(port-forward)——')
  kubectl -n dlp-mw port-forward svc/minio 9101:9001        # MinIO Console (dlp_minio / dlp@MinIO2026)
  kubectl -n dlp-mw port-forward svc/opensearch 9200:9200   # OpenSearch (admin / DlpAdmin@2026)
  kubectl -n dlp-mw port-forward svc/temporal 8188:8088     # Temporal UI
  kubectl -n dlp-mw port-forward svc/postgres 5432:5432     # PostgreSQL (dlp / dlp@2026)

$(c_cyn '—— 清理 ——')
  bash ${HERE}/down.sh
EOF
