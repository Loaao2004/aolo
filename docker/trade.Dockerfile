# syntax=docker/dockerfile:1
# Phase 3.5：交易/资金域独立服务镜像（购物车/订单/支付/售后/资金/营销/评价收藏 + 定时任务，端口 8086）
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY aolo-backend/ ./
RUN --mount=type=cache,target=/root/.m2 mvn -q -DskipTests package

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
ENV TZ=Asia/Shanghai
COPY --from=build /build/aolo-trade-service/target/aolo-trade-service-0.0.1-SNAPSHOT.jar /app/app.jar
EXPOSE 8086
ENTRYPOINT ["java", "-Duser.timezone=Asia/Shanghai", "-jar", "/app/app.jar"]
