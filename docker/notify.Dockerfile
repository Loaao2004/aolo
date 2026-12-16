# syntax=docker/dockerfile:1
# 方案 B：通知推送微服务镜像（WebSocket + Redis 订阅），复用后端 Maven 多模块构建上下文
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY aolo-backend/ ./
RUN --mount=type=cache,target=/root/.m2 mvn -q -DskipTests package

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
ENV TZ=Asia/Shanghai
COPY --from=build /build/aolo-notify-service/target/aolo-notify-service-0.0.1-SNAPSHOT.jar /app/app.jar
EXPOSE 8083
ENTRYPOINT ["java", "-Duser.timezone=Asia/Shanghai", "-jar", "/app/app.jar"]
