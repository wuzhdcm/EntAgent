#!/usr/bin/env bash
set -euo pipefail

/opt/rocketmq/bin/mqshutdown broker >/dev/null 2>&1 || true
/opt/rocketmq/bin/mqshutdown namesrv >/dev/null 2>&1 || true
pkill -x minio >/dev/null 2>&1 || true

for _ in $(seq 1 30); do
  if ! pgrep -f 'org.apache.rocketmq.broker.BrokerStartup' >/dev/null \
      && ! pgrep -f 'org.apache.rocketmq.namesrv.NamesrvStartup' >/dev/null \
      && ! pgrep -x minio >/dev/null; then
    break
  fi
  sleep 1
done

if pgrep -f 'org.apache.rocketmq.broker.BrokerStartup' >/dev/null \
    || pgrep -f 'org.apache.rocketmq.namesrv.NamesrvStartup' >/dev/null \
    || pgrep -x minio >/dev/null; then
  echo 'Timed out waiting for RocketMQ or MinIO to stop.' >&2
  exit 1
fi

service redis-server stop >/dev/null 2>&1 || true
service postgresql stop >/dev/null 2>&1 || true

echo 'Ragent WSL services stopped.'
