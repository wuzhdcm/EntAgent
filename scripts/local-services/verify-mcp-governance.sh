#!/usr/bin/env bash
set -euo pipefail

BASE_URL=${RAGENT_BASE_URL:-http://127.0.0.1:9090/api/ragent}
DEMO_USERNAME=${RAGENT_DEMO_USERNAME:?Set RAGENT_DEMO_USERNAME for the local admin account}
DEMO_PASSWORD=${RAGENT_DEMO_PASSWORD:?Set RAGENT_DEMO_PASSWORD for the local admin account}
DB_HOST=${RAGENT_DB_HOST:-127.0.0.1}
DB_PORT=${RAGENT_DB_PORT:-5432}
DB_NAME=${RAGENT_DB_NAME:-ragent}
DB_USERNAME=${RAGENT_DB_USERNAME:-postgres}
DB_PASSWORD=${RAGENT_DB_PASSWORD:-postgres}

json_value() {
  local expression=$1
  python3 -c "import json,sys; value=json.load(sys.stdin); print($expression)"
}

login_payload=$(printf '{"username":"%s","password":"%s"}' "$DEMO_USERNAME" "$DEMO_PASSWORD")
login_response=$(curl -fsS -X POST "$BASE_URL/auth/login" \
  -H 'Content-Type: application/json' -d "$login_payload")
token=$(printf '%s' "$login_response" | json_value "value['data']['token']")
test -n "$token"
echo 'login: OK'

invoke_demo() {
  curl -fsS -X POST "$BASE_URL/admin/mcp-governance/demo/invoke" \
    -H "Authorization: $token" -H 'Content-Type: application/json' -d "$1"
}

missing_response=$(invoke_demo '{
  "question":"帮我创建 IT 工单",
  "role":"admin",
  "title":"VPN 无法连接"
}')
missing_status=$(printf '%s' "$missing_response" | json_value "value['data']['status']")
missing_fields=$(printf '%s' "$missing_response" | json_value "','.join(value['data']['missingParameters'])")
echo "clarification: status=$missing_status missing=$missing_fields"

denied_response=$(invoke_demo '{
  "question":"创建 IT 工单",
  "role":"user",
  "title":"VPN 无法连接",
  "description":"远程办公网络无法建立 VPN",
  "priority":"HIGH"
}')
denied_status=$(printf '%s' "$denied_response" | json_value "value['data']['status']")
denied_request_id=$(printf '%s' "$denied_response" | json_value "value['data']['requestId']")
echo "role-policy: status=$denied_status requestId=$denied_request_id"

pending_response=$(invoke_demo '{
  "question":"创建 IT 工单",
  "role":"admin",
  "title":"VPN 无法连接",
  "description":"远程办公网络无法建立 VPN",
  "priority":"HIGH"
}')
pending_status=$(printf '%s' "$pending_response" | json_value "value['data']['status']")
request_id=$(printf '%s' "$pending_response" | json_value "value['data']['requestId']")
trace_id=$(printf '%s' "$pending_response" | json_value "value['data']['traceId']")
echo "approval-request: status=$pending_status requestId=$request_id traceId=$trace_id"

approve_once=$(curl -fsS -X POST \
  "$BASE_URL/admin/mcp-governance/calls/$request_id/approve" -H "Authorization: $token")
first_status=$(printf '%s' "$approve_once" | json_value "value['data']['approvalStatus']")
first_executed=$(printf '%s' "$approve_once" | json_value "value['data']['executed']")
echo "first-approval: status=$first_status executed=$first_executed"

approve_twice=$(curl -fsS -X POST \
  "$BASE_URL/admin/mcp-governance/calls/$request_id/approve" -H "Authorization: $token")
second_status=$(printf '%s' "$approve_twice" | json_value "value['data']['approvalStatus']")
second_message=$(printf '%s' "$approve_twice" | json_value "value['data']['message']")
echo "duplicate-approval: status=$second_status message=$second_message"

nodes_response=$(curl -fsS "$BASE_URL/rag/traces/runs/$trace_id/nodes" -H "Authorization: $token")
node_names=$(printf '%s' "$nodes_response" | json_value "' -> '.join(item['nodeName'] for item in value['data'])")
echo "trace: $node_names"

db_evidence=$(PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USERNAME" -d "$DB_NAME" -At \
  -c "SELECT c.approval_status || '|' || c.policy_decision || '|' || c.risk_level || '|' || COUNT(t.id)
      FROM t_mcp_tool_call c
      LEFT JOIN t_it_service_ticket t ON t.request_id = c.request_id AND t.deleted = 0
      WHERE c.request_id = '$request_id' AND c.deleted = 0
      GROUP BY c.approval_status, c.policy_decision, c.risk_level;")
echo "database: approval|policy|risk|ticketCount=$db_evidence"
