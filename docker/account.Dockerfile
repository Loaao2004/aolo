# syntax=docker/dockerfile:1
# Phase 3.3：账户域独立服务镜像（account + auth 合并，端口 8084）
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY aolo-backend/ ./
RUN --mount=type=cache,target=/root/.m2 mvn -q -DskipTests package

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
ENV TZ=Asia/Shanghai
COPY --from=build /build/aolo-account-service/target/aolo-account-service-0.0.1-SNAPSHOT.jar /app/app.jar
EXPOSE 8084
ENTRYPOINT ["java", "-Duser.timezone=Asia/Shanghai", "-jar", "/app/app.jar"]
