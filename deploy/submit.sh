#!/usr/bin/env bash
# =============================================================================
# 提交 flink-jobs 作业到 Flink session 集群(REST, 非 local 嵌入模式)
#
# 前置:
#   1. flink-jobs 已构建: cd <repo> && JAVA_HOME=<jdk17> ./mvnw -am -pl flink-jobs clean package
#      产物: flink-jobs/target/flink-jobs.jar
#   2. Flink session 集群已起(docker: bash deploy/docker/up.sh; k8s: kubectl apply -f deploy/k8s/middleware/19-flink.yaml)
#
# 用法:
#   bash deploy/submit.sh            # 提交/更新作业到 docker compose 集群
#   MODE=k8s bash deploy/submit.sh   # 提交到 k8s 集群
#   PARALLELISM=8 bash deploy/submit.sh
# =============================================================================
set -euo pipefail

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "${HERE}/.." && pwd)"
JAR="${ROOT}/flink-jobs/target/flink-jobs.jar"
MAIN_CLASS="com.dlp.flink.FlinkJobsBootstrap"
PARALLELISM="${PARALLELISM:-8}"
MODE="${MODE:-docker}"

if [ ! -f "${JAR}" ]; then
  echo "✗ 未找到 ${JAR}" >&2
  echo "  请先构建: JAVA_HOME=<jdk17> ./mvnw -am -pl flink-jobs clean package" >&2
  exit 1
fi

if [ "${MODE}" = "k8s" ]; then
  echo "► 经 kubectl 提交到 k8s Flink 集群(dlp-mw/flink-jobmanager)"
  kubectl -n dlp-mw exec deployment/flink-jobmanager -- \
    flink run -m localhost:8081 -c "${MAIN_CLASS}" -p "${PARALLELISM}" /opt/flink-jobs/flink-jobs.jar
else
  echo "► 经 docker exec 提交到 docker Flink 集群(dlp-flink-jobmanager)"
  docker exec -i dlp-flink-jobmanager \
    flink run -m localhost:8081 -c "${MAIN_CLASS}" -p "${PARALLELISM}" /opt/flink-jobs/flink-jobs.jar
fi

echo "✓ flink-jobs 已提交(规则热加载经 policy-updates 广播; UEBA 基线经 ueba-baselines 回流)"
