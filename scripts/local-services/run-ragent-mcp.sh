#!/usr/bin/env bash
set -euo pipefail

JAR=/mnt/c/Users/13605/Desktop/ragent/mcp-server/target/mcp-server-0.0.1-SNAPSHOT.jar
PID_FILE=/var/lib/ragent/ragent-mcp.pid

mkdir -p /var/log/ragent /var/lib/ragent
if [[ -f /etc/ragent/ragent.env ]]; then
  set -a
  source /etc/ragent/ragent.env
  set +a
fi
echo $$ >"$PID_FILE"
exec java -Xms128m -Xmx384m -jar "$JAR" \
  --server.address=127.0.0.1 \
  >>/var/log/ragent/ragent-mcp.log 2>&1
