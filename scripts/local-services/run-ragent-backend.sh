#!/usr/bin/env bash
set -euo pipefail

JAR=/mnt/c/Users/13605/Desktop/ragent/bootstrap/target/bootstrap-0.0.1-SNAPSHOT.jar
LOG_DIR=/var/log/ragent
PID_FILE=/var/lib/ragent/ragent-backend.pid

mkdir -p "$LOG_DIR" /var/lib/ragent
if [[ -f /etc/ragent/ragent.env ]]; then
  set -a
  source /etc/ragent/ragent.env
  set +a
fi
echo $$ >"$PID_FILE"
exec java -Xms256m -Xmx768m -jar "$JAR" \
  --server.address=0.0.0.0 \
  >>"$LOG_DIR/ragent-backend.log" 2>&1
