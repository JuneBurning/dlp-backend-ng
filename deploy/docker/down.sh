#!/usr/bin/env bash
# =============================================================================
# DLP 平台 Docker 停止/清理脚本
# 用法: bash deploy/docker/down.sh        # 仅停容器, 保留数据卷
#       bash deploy/docker/down.sh -v     # 连数据卷一起删(慎用, 数据全丢)
# =============================================================================
set -euo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE="docker compose -f ${HERE}/docker-compose.yml"

case "${1:-all}" in
  -v)
    echo "停止全部并删除数据卷(数据全丢)..."
    ${COMPOSE} down -v --remove-orphans
    ;;
  all)
    echo "停止全部容器(保留数据卷)..."
    ${COMPOSE} down --remove-orphans
    ;;
  *)
    echo "用法: bash down.sh [all|-v]"; exit 1
    ;;
esac
echo "完成。"
