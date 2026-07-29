#!/usr/bin/env bash
set -euo pipefail

ROCKETMQ_HOME=/opt/rocketmq
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
RAGENT_RUNTIME=/var/lib/ragent
RAGENT_LOG_DIR=/var/log/ragent
BROKER_CONFIG=/mnt/c/Users/13605/Desktop/ragent/scripts/local-services/broker.conf

mkdir -p "$RAGENT_RUNTIME/minio" "$RAGENT_RUNTIME/rocketmq-store" "$RAGENT_LOG_DIR"

wait_for_port() {
  local port=$1
  local service_name=$2
  local timeout_seconds=$3

  for _ in $(seq 1 "$timeout_seconds"); do
    if (echo >/dev/tcp/127.0.0.1/"$port") >/dev/null 2>&1; then
      echo "$service_name is ready."
      return 0
    fi
    sleep 1
  done

  echo "$service_name did not become ready on port $port." >&2
  return 1
}

service postgresql start >/dev/null 2>&1 || true
service redis-server start >/dev/null 2>&1 || true

if ! pgrep -f 'org.apache.rocketmq.namesrv.NamesrvStartup' >/dev/null; then
  JAVA_OPT_EXT='-Xms256m -Xmx256m -Xmn128m -XX:MaxDirectMemorySize=128m' \
    nohup "$ROCKETMQ_HOME/bin/mqnamesrv" >"$RAGENT_LOG_DIR/rocketmq-namesrv.log" 2>&1 &
fi

for _ in $(seq 1 30); do
  if (echo >/dev/tcp/127.0.0.1/9876) >/dev/null 2>&1; then
    break
  fi
  sleep 1
done

if ! pgrep -f 'org.apache.rocketmq.broker.BrokerStartup' >/dev/null; then
  JAVA_OPT_EXT='-Xms512m -Xmx512m -Xmn256m -XX:MaxDirectMemorySize=512m -XX:-AlwaysPreTouch' \
    NAMESRV_ADDR=127.0.0.1:9876 \
    nohup "$ROCKETMQ_HOME/bin/mqbroker" -c "$BROKER_CONFIG" \
      >"$RAGENT_LOG_DIR/rocketmq-broker.log" 2>&1 &
fi

if ! (echo >/dev/tcp/127.0.0.1/9000) >/dev/null 2>&1; then
  pkill -x minio >/dev/null 2>&1 || true
  setsid -f env MINIO_ROOT_USER=rustfsadmin MINIO_ROOT_PASSWORD=rustfsadmin \
    /usr/local/bin/minio server "$RAGENT_RUNTIME/minio" \
    --address 127.0.0.1:9000 --console-address 127.0.0.1:9001 \
    >>"$RAGENT_LOG_DIR/minio.log" 2>&1 </dev/null
fi

wait_for_port 9876 "RocketMQ NameServer" 30
wait_for_port 10911 "RocketMQ Broker" 30
wait_for_port 9000 "MinIO" 30

echo 'Ragent WSL services started.'
