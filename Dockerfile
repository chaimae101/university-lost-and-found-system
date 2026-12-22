# Single-image production build for The Found Desk:
#   1. build the Vue SPA with Vite
#   2. build the Spring Boot API (migrations are bundled from database/migrations)
#   3. serve both from one JRE process so the browser, API, cookies, CSRF and
#      WebSocket share one HTTPS origin.

FROM node:24-alpine AS frontend-build
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9.12-eclipse-temurin-21 AS backend-build
WORKDIR /build/backend
COPY backend/pom.xml ./
RUN mvn --batch-mode -q dependency:go-offline
COPY backend/src ./src
COPY database/migrations /build/database/migrations
RUN mvn --batch-mode -q -DskipTests package

FROM eclipse-temurin:21-jre AS runtime
RUN groupadd --system app \
    && useradd --system --gid app --home-dir /app --create-home app \
    && mkdir -p /app/static /data/report-images /data/private-evidence \
    && chown -R app:app /app /data
WORKDIR /app
COPY --from=backend-build /build/backend/target/lost-and-found-api-*.jar /app/app.jar
COPY --from=frontend-build /build/frontend/dist /app/static
COPY docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
RUN chmod 0755 /usr/local/bin/docker-entrypoint.sh

# The container starts as root only long enough for the entrypoint to prepare
# root-owned volume mounts (Railway mounts volumes as root), then drops to the
# unprivileged "app" user for the Java process.
ENV SPRING_WEB_RESOURCES_STATIC_LOCATIONS=file:/app/static/ \
    REPORT_IMAGE_DIRECTORY=/data/report-images \
    CLAIM_EVIDENCE_DIRECTORY=/data/private-evidence \
    SERVER_FORWARD_HEADERS_STRATEGY=native \
    JAVA_OPTS="-Xms128m -Xmx512m"
EXPOSE 8080

# Platforms such as Render or Railway provide PORT; local Docker defaults to 8080.
ENTRYPOINT ["/usr/local/bin/docker-entrypoint.sh"]
