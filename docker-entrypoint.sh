#!/bin/sh
# Runtime entrypoint for the single-image Found Desk deployment.
#
# Railway (and some other Docker platforms) mount persistent volumes owned by
# root, while the Java process should run as the unprivileged "app" user.
# Prepare only the upload directories as root, then drop privileges via setpriv.
set -eu

REPORT_DIR="${REPORT_IMAGE_DIRECTORY:-/data/report-images}"
EVIDENCE_DIR="${CLAIM_EVIDENCE_DIRECTORY:-/data/private-evidence}"

mkdir -p "$REPORT_DIR" "$EVIDENCE_DIR"

if [ "$(id -u)" = "0" ]; then
    chown -R app:app "$REPORT_DIR" "$EVIDENCE_DIR"
    exec setpriv --reuid=app --regid=app --init-groups \
        java $JAVA_OPTS -Dserver.port="${PORT:-8080}" -jar /app/app.jar
fi

exec java $JAVA_OPTS -Dserver.port="${PORT:-8080}" -jar /app/app.jar
