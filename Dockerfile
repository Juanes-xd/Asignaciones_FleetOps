# ── Stage 1: Build ───────────────────────────────────────────────────────────
FROM eclipse-temurin:21.0.3_9-jdk-alpine3.19 AS builder

WORKDIR /build

# Cachear dependencias antes de copiar el código fuente
COPY pom.xml .
RUN --mount=type=cache,target=/root/.m2 \
    mvn dependency:go-offline -B 2>/dev/null || true

# Copiar código y compilar
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 \
    mvn package -DskipTests -B && \
    mv target/asignaciones-*.jar target/app.jar

# ── Stage 2: Runtime ─────────────────────────────────────────────────────────
FROM eclipse-temurin:21.0.3_9-jre-alpine3.19

# Usuario no-root
RUN addgroup -S fleetops && adduser -S fleetops -G fleetops

WORKDIR /app

COPY --from=builder /build/target/app.jar app.jar

RUN chown fleetops:fleetops app.jar

USER fleetops

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
