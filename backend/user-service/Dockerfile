# --- Stage 1: Build (folosit automat local la `docker compose up --build`) ---
FROM maven:3.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

COPY pom.xml .
RUN mvn dependency:go-offline -B || true

COPY src ./src
RUN mvn clean package -DskipTests -B

# --- Stage 2: Base Runtime ---
FROM eclipse-temurin:21-jre-alpine AS runtime-base
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup

# Portul specific serviciului: 8761 / 8080 / 8081 / 8082 / 8083 / 8084
EXPOSE 8084

ENV JAVA_OPTS="-Xms64m -Xmx256m"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]

# --- Stage 3a: CI Runtime (folosește .jar-ul deja compilat de job-ul backend-build) ---
FROM runtime-base AS ci-runtime
COPY --chown=appuser:appgroup target/*.jar app.jar
USER appuser

# --- Stage 3b: Default Runtime (pentru build local multi-stage) ---
FROM runtime-base AS final
COPY --from=builder --chown=appuser:appgroup /build/target/*.jar app.jar
USER appuser