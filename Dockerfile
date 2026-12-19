# HR CRM backend image (Render has no native Java runtime, so the API runs from this Dockerfile).
# Build:  docker build -t hr-crm .
# Run:    docker run -p 8080:8080 --env-file .env.prod hr-crm
# The frontend (hr-frontend) is deployed separately as a static site, see render.yaml.

# ── Build stage: compile every module and package app/target/hr-crm.jar ─────────
FROM eclipse-temurin:17-jdk AS build
WORKDIR /workspace

# Maven wrapper and poms first, so dependency downloads are cached between builds.
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY common/pom.xml common/
COPY auth/pom.xml auth/
COPY notification/pom.xml notification/
COPY platform/pom.xml platform/
COPY tenant/pom.xml tenant/
COPY ai/pom.xml ai/
COPY app/pom.xml app/
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline -DskipTests || true

COPY common/src common/src
COPY auth/src auth/src
COPY notification/src notification/src
COPY platform/src platform/src
COPY tenant/src tenant/src
COPY ai/src ai/src
COPY app/src app/src
# Tests run in CI / locally (./mvnw test) before merging; the image build only packages.
RUN ./mvnw -B -q package -DskipTests

# ── Runtime stage: JRE only, non-root user ───────────────────────────────────────
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --uid 10001 hrcrm
COPY --from=build /workspace/app/target/hr-crm.jar /app/hr-crm.jar
USER hrcrm

# Render sets PORT (default 10000); the app reads server.port=${PORT:8080}.
# JVM flags are sized for a 512 MB instance (Render free and starter); measured about 450 MB RSS with no swap.
# On a bigger plan, override JAVA_OPTS in Render (e.g. -XX:MaxRAMPercentage=70) for more heap.
ENV PORT=8080 \
    JAVA_OPTS="-XX:MaxRAMPercentage=45 -XX:+UseSerialGC -Xss512k -XX:ReservedCodeCacheSize=48m -XX:MaxMetaspaceSize=160m -XX:MaxDirectMemorySize=32m -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/hr-crm.jar"]
