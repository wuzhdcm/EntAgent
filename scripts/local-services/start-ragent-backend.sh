#!/usr/bin/env bash
set -euo pipefail

PID_FILE=/var/lib/ragent/ragent-backend.pid
RUNNER=/mnt/c/Users/13605/Desktop/ragent/scripts/local-services/run-ragent-backend.sh

mkdir -p /var/log/ragent /var/lib/ragent

if [[ -f "$PID_FILE" ]] && kill -0 "$(cat "$PID_FILE")" 2>/dev/null; then
  echo "Ragent backend is already running (PID $(cat "$PID_FILE"))."
  exit 0
fi

rm -f "$PID_FILE"
setsid -f bash "$RUNNER" </dev/null

for _ in $(seq 1 20); do
  if [[ -f "$PID_FILE" ]]; then
    echo "Ragent backend started (PID $(cat "$PID_FILE"))."
    exit 0
  fi
  sleep 0.25
done

echo 'Ragent backend failed to create its PID file.' >&2
exit 1
