#!/usr/bin/env bash
# 生成 15 个微服务的 K8s manifests(Deployment + Service)
# 每个服务统一 envFrom [dlp-app-config, dlp-mw-secret, dlp-jwt-secret] ——
# ConfigMap 装全量连接变量 + provider 翻转开关, 两个 Secret 装中间件密码与 JWT。
# 各服务只读自己 application.yml 里定义的变量, 多挂无害。
# gateway-service 额外设 SPRING_PROFILES_ACTIVE=k8s(加载 application-k8s.yml 的 Service DNS 路由 + redis.dlp-mw)。
set -euo pipefail

# service|port
SVC_LIST="
ingest-gateway|8081
policy-service|8082
stream-processor|8083
audit-service|8084
dlp-center|8085
xdr-service|8086
ueba-service|8087
zero-trust-service|8088
soar-service|8089
investigation-service|8090
aidr-service|8091
compliance-service|8092
platform-service|8093
retention-service|8094
gateway-service|8095
"

for line in $SVC_LIST; do
  svc="${line%%|*}"
  port="${line##*|}"
  # gateway-service 暴露 NodePort 供外部访问
  if [ "$svc" = "gateway-service" ]; then
    svc_block="  type: NodePort"
    port_block="    - name: http
      port: ${port}
      targetPort: ${port}
      nodePort: 30095"
  else
    svc_block=""
    port_block="    - { name: http, port: ${port}, targetPort: ${port} }"
  fi
  # gateway 用 k8s profile(application-k8s.yml), 其余服务不设 profile(用各自 application.yml 默认 + env 覆盖)
  if [ "$svc" = "gateway-service" ]; then
    profile_env="          env:
            - name: SPRING_PROFILES_ACTIVE
              value: k8s
"
  else
    profile_env=""
  fi
  cat > "10-${svc}.yaml" <<EOF
# ${svc} (port ${port})
apiVersion: v1
kind: Service
metadata:
  name: ${svc}
  namespace: dlp-svc
spec:
${svc_block}
  selector: { app: ${svc} }
  ports:
${port_block}
---
apiVersion: apps/v1
kind: Deployment
metadata:
  name: ${svc}
  namespace: dlp-svc
spec:
  replicas: 1
  selector: { matchLabels: { app: ${svc} } }
  template:
    metadata: { labels: { app: ${svc} } }
    spec:
      containers:
        - name: ${svc}
          image: dlp/${svc}:0.1.0
          imagePullPolicy: IfNotPresent
          ports: [{ containerPort: ${port} }]
${profile_env}          envFrom:
            - configMapRef: { name: dlp-app-config }
            - secretRef: { name: dlp-mw-secret }
            - secretRef: { name: dlp-jwt-secret }
          readinessProbe:
            tcpSocket: { port: ${port} }
            initialDelaySeconds: 60
            periodSeconds: 10
            failureThreshold: 30
          livenessProbe:
            tcpSocket: { port: ${port} }
            initialDelaySeconds: 120
            periodSeconds: 20
          resources:
            requests: { cpu: 200m, memory: 512Mi }
            limits: { cpu: "1", memory: 1Gi }
EOF
done

echo "generated:"; ls -1 10-*.yaml
