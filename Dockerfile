# =============================================================
# HR CRM: single-container image (web app + API) for Render
#
# One process, one port: Spring Boot serves the API (/api/**, /auth/**, /actuator/**) and the built React web
# app (every other path, React Router owns those URLs) from /app/web. The browser talks to one origin, so there
# is no CORS and no second Render service. Unlike a Next.js app there is no Node at runtime: Vite builds plain
# files, so the image is just a JRE.
#
# Build:  docker build -t hr-crm .
# Run:    docker run -p 10000:10000 -e PORT=10000 --env-file .env.prod hr-crm
#         then open http://localhost:10000
# =============================================================

# ── Stage 1: backend (Maven) ──────────────────────────────────
FROM eclipse-temurin:25-jdk AS backend-build
WORKDIR /workspace

# Maven wrapper and poms first, so the dependency layer is cached until a pom changes.
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY common/pom.xml       common/
COPY auth/pom.xml         auth/
COPY notification/pom.xml notification/
COPY platform/pom.xml     platform/
COPY tenant/pom.xml       tenant/
COPY ai/pom.xml           ai/
COPY app/pom.xml          app/
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline -DskipTests || true

COPY common/src       common/src
COPY auth/src         auth/src
COPY notification/src notification/src
COPY platform/src     platform/src
COPY tenant/src       tenant/src
COPY ai/src           ai/src
COPY app/src          app/src
# Tests run locally / in CI (./mvnw verify) before merging; the image build only packages.
RUN ./mvnw -B -q package -DskipTests

# ── Stage 2: frontend (Vite static build) ────────────────────
FROM node:20-bookworm-slim AS frontend-build
WORKDIR /web

COPY hr-frontend/package.json hr-frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY hr-frontend/ ./
# Mode "render" (hr-frontend/.env.render): API on the same origin, so VITE_API_BASE_URL is empty.
RUN npm run build:render

# ── Stage 3: runtime (JRE only, non-root) ────────────────────
FROM eclipse-temurin:25-jre
WORKDIR /app
RUN useradd --system --uid 10001 hrcrm
COPY --from=backend-build  /workspace/app/target/hr-crm.jar /app/hr-crm.jar
COPY --from=frontend-build /web/dist                        /app/web
USER hrcrm

# APP_WEB_DIR is part of the image layout (where stage 2 put the web app), not a per-environment setting.
# Render sets PORT (10000 by default); the app reads server.port=${PORT:8080}.
# JVM flags are sized for a 512 MB instance (Render free and starter): about 450 MB RSS measured with no swap.
# On a bigger plan, override JAVA_OPTS in Render (e.g. -XX:MaxRAMPercentage=70) for more heap.
ENV APP_WEB_DIR=/app/web \
    SPRING_PROFILES_ACTIVE=prod \
    PORT=10000 \
    JAVA_OPTS="-XX:MaxRAMPercentage=45 -XX:+UseSerialGC -Xss512k -XX:ReservedCodeCacheSize=48m -XX:MaxMetaspaceSize=160m -XX:MaxDirectMemorySize=32m -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError"
EXPOSE 10000
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/hr-crm.jar"]
