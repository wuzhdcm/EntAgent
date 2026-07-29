#!/usr/bin/env bash
set -euo pipefail

PID_FILE=/var/lib/ragent/ragent-mcp.pid
if [[ -f "$PID_FILE" ]]; then
  PID=$(cat "$PID_FILE")
  kill "$PID" 2>/dev/null || true
  rm -f "$PID_FILE"
fi
echo 'Ragent MCP Server stopped.'
