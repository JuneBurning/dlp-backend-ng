#!/usr/bin/env bash
# =============================================================================
# DLP 平台 Kubernetes(kind)清理脚本
# 用法: bash deploy/k8s/down.sh        # 删除所有部署资源(保留集群)
#       bash deploy/k8s/down.sh cluster  # 连 kind 集群一起删
# =============================================================================
set -euo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CLUSTER="${CLUSTER_NAME:-dlp}"

case "${1:-res}" in
  cluster)
    echo "删除 kind 集群 ${CLUSTER}(含全部资源)..."
    kind delete cluster --name "${CLUSTER}"
    ;;
  res|"")
    echo "删除 DLP 部署资源(保留 kind 集群)..."
    kubectl delete -f "${HERE}/services/" --ignore-not-found=true 2>/dev/null || true
    kubectl delete -f "${HERE}/services/00-config.yaml" --ignore-not-found=true 2>/dev/null || true
    kubectl delete -f "${HERE}/middleware/" --ignore-not-found=true 2>/dev/null || true
    kubectl delete -f "${HERE}/00-namespace.yaml" --ignore-not-found=true 2>/dev/null || true
    echo "完成。"
    ;;
  *)
    echo "用法: bash down.sh [res|cluster]"; exit 1
    ;;
esac
