# Stage 1: Build executable Spring Boot JAR
FROM maven:3.9.6-eclipse-temurin-21 AS builder
WORKDIR /workspace

COPY pom.xml ./
COPY eureka-server/pom.xml eureka-server/
COPY api-gateway/pom.xml api-gateway/
COPY auth-service/pom.xml auth-service/
COPY candidate-service/pom.xml candidate-service/
COPY job-service/pom.xml job-service/
COPY application-service/pom.xml application-service/
COPY pipeline-service/pom.xml pipeline-service/
COPY interview-service/pom.xml interview-service/
COPY notification-service/pom.xml notification-service/

RUN mvn -B -pl notification-service dependency:go-offline
COPY notification-service/src notification-service/src
RUN mvn -B -pl notification-service package -DskipTests

# Stage 2: Lightweight JRE runtime
FROM eclipse-temurin:21-jre-alpine
RUN apk add --no-cache curl \
    && addgroup -S appgroup \
    && adduser -S appuser -G appgroup
WORKDIR /app

COPY --from=builder /workspace/notification-service/target/*.jar /app/app.jar
USER appuser

EXPOSE 8087
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=5 \
  CMD curl -fsS http://127.0.0.1:8087/actuator/health || exit 1

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
