# syntax=docker/dockerfile:1
# =============================================================================
# DLP 安全运营平台 —— 通用微服务镜像
# 构建上下文 = 仓库根目录,通过 --build-arg SERVICE 指定要打包的子模块。
#
# 说明:
#   1) 父 pom 不是 spring-boot-starter-parent, 11 个服务未绑定 repackage execution,
#      因此这里显式调用 spring-boot:repackage goal 产出可执行 fat jar(无需改 pom)。
#   2) 在 Linux 容器内用 UTF-8 构建, 天然规避 Windows 中文路径/GBK fork 损坏问题。
#
# 构建示例(在仓库根执行):
#   docker build -t dlp/ingest-gateway -f deploy/docker/Dockerfile \
#       --build-arg SERVICE=ingest-gateway --build-arg PORT=8081 .
# =============================================================================

ARG SERVICE=platform-service
ARG PORT=8093

# ---------- Stage 1: 构建 ----------
FROM maven:3.9-eclipse-temurin-17 AS builder
ARG SERVICE
WORKDIR /build
# 先拷 pom 与 wrapper 利用缓存
COPY pom.xml ./
COPY mvnw ./
COPY .mvn .mvn
# 再拷全部模块源码
COPY . .
# -am 连带构建 platform-common 等依赖模块; package 后显式 repackage 产 fat jar
RUN mvn -q -pl ${SERVICE} -am clean package -DskipTests \
    && mvn -q -pl ${SERVICE} spring-boot:repackage -DskipTests

# ---------- Stage 2: 运行 ----------
FROM eclipse-temurin:17-jre
ARG SERVICE
ARG PORT
# SPRING_PROFILES_ACTIVE 由 docker-compose / k8s 按需注入(docker=docker profile, k8s=k8s profile)。
# 不在镜像层硬编码,避免覆盖部署侧的 provider 翻转与连接变量。
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:+UseG1GC"
WORKDIR /app
# fat jar 固定命名: <artifactId>-0.1.0-SNAPSHOT.jar
COPY --from=builder /build/${SERVICE}/target/${SERVICE}-0.1.0-SNAPSHOT.jar app.jar
EXPOSE ${PORT}
ENTRYPOINT ["sh","-c","exec java $JAVA_OPTS -jar /app/app.jar"]
