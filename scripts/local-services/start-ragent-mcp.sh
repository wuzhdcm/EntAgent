#!/usr/bin/env bash
set -euo pipefail

PID_FILE=/var/lib/ragent/ragent-mcp.pid
RUNNER=/mnt/c/Users/13605/Desktop/ragent/scripts/local-services/run-ragent-mcp.sh

if [[ -f "$PID_FILE" ]] && kill -0 "$(cat "$PID_FILE")" 2>/dev/null; then
  echo "Ragent MCP Server is already running (PID $(cat "$PID_FILE"))."
  exit 0
fi

rm -f "$PID_FILE"
setsid -f bash "$RUNNER" </dev/null
echo 'Ragent MCP Server starting.'

