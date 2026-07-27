# syntax=docker/dockerfile:1

# ---- build ----------------------------------------------------------------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q -DskipTests package

# ---- run ------------------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

RUN addgroup -S cleveft && adduser -S cleveft -G cleveft
COPY --from=build /build/target/*.jar app.jar
USER cleveft

EXPOSE 8080
# Short DNS TTLs are essential here. The JVM caches successful lookups, and
# container IPs are reassigned whenever a service is rebuilt — so a long-lived
# gateway keeps dialling the address a *different* service now answers on.
# Observed in practice: examprep traffic routed at the transcription IP.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -Dsun.net.inetaddr.ttl=5 -Dsun.net.inetaddr.negative.ttl=0"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
