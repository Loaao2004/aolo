# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY aolo-backend/ ./
RUN --mount=type=cache,target=/root/.m2 mvn -q -DskipTests package

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
ENV TZ=Asia/Shanghai
RUN mkdir -p /app/uploads
COPY --from=build /build/aolo-admin/target/aolo-admin-0.0.1-SNAPSHOT.jar /app/app.jar
COPY docker/demo-uploads/ /opt/demo-uploads/
COPY docker/entrypoint.sh /entrypoint.sh
RUN chmod +x /entrypoint.sh
EXPOSE 8082
ENTRYPOINT ["/entrypoint.sh", "java", "-Duser.timezone=Asia/Shanghai", "-jar", "/app/app.jar"]
