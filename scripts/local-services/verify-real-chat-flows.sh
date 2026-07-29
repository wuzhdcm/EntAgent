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

full_sse=$(mktemp)
missing_sse=$(mktemp)
knowledge_sse=$(mktemp)
trap 'rm -f "$full_sse" "$missing_sse" "$knowledge_sse"' EXIT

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

stream_chat() {
  local question=$1
  local output=$2
  curl -fsS -G -N --no-buffer "$BASE_URL/rag/v3/chat" \
    -H "Authorization: $token" \
    --data-urlencode "question=$question" \
    --data-urlencode 'deepThinking=false' >"$output"
}

print_sse_summary() {
  local label=$1
  local file=$2
  python3 - "$label" "$file" <<'PY'
import json
import sys

label, path = sys.argv[1:]
events = []
payloads = []
current_event = None
with open(path, encoding="utf-8") as stream:
    for raw_line in stream:
        line = raw_line.rstrip("\r\n")
        if line.startswith("event:"):
            current_event = line.split(":", 1)[1].strip()
            events.append(current_event)
        elif line.startswith("data:"):
            value = line.split(":", 1)[1].strip()
            try:
                payloads.append((current_event, json.loads(value)))
            except json.JSONDecodeError:
                payloads.append((current_event, value))

messages = []
tool_statuses = []
source_count = 0
conversation_id = None
task_id = None
for event, payload in payloads:
    if event == "meta" and isinstance(payload, dict):
        conversation_id = payload.get("conversationId")
        task_id = payload.get("taskId")
    elif event == "message" and isinstance(payload, dict) and payload.get("type") == "response":
        messages.append(payload.get("delta", ""))
    elif event == "tool_status" and isinstance(payload, dict):
        tool_statuses.append(payload)
    elif event == "finish" and isinstance(payload, dict):
        source_count = len(payload.get("sources") or [])

answer = "".join(messages).replace("\n", " ")
statuses = ",".join(f"{item.get('stage')}:{item.get('status')}" for item in tool_statuses)
event_summary = ",".join(
    f"{event}:{events.count(event)}" for event in dict.fromkeys(events)
)
print(f"{label}: events={event_summary}")
print(f"{label}: conversationId={conversation_id} taskId={task_id} sources={source_count}")
print(f"{label}: toolStatus={statuses or 'none'}")
print(f"{label}: answer={answer[:300]}")
PY
}

stream_chat '年假如何计算，生病请假需要什么材料？' "$knowledge_sse"
print_sse_summary 'knowledge-chat' "$knowledge_sse"

knowledge_conversation_id=$(python3 - "$knowledge_sse" <<'PY'
import json
import sys

conversation_id = None
sources = []
current_event = None
with open(sys.argv[1], encoding="utf-8") as stream:
    for raw_line in stream:
        line = raw_line.rstrip("\r\n")
        if line.startswith("event:"):
            current_event = line.split(":", 1)[1].strip()
        elif line.startswith("data:"):
            try:
                payload = json.loads(line.split(":", 1)[1].strip())
            except json.JSONDecodeError:
                continue
            if current_event == "meta" and isinstance(payload, dict):
                conversation_id = payload.get("conversationId")
            elif current_event == "finish" and isinstance(payload, dict):
                sources = payload.get("sources") or []

if not conversation_id:
    raise SystemExit("knowledge chat did not return a conversationId")
if not any(source.get("docName") == "人事制度.md" for source in sources):
    raise SystemExit("knowledge chat did not return 人事制度.md in finish sources")
print(conversation_id)
PY
)

knowledge_history=$(curl -fsS \
  "$BASE_URL/conversations/$knowledge_conversation_id/messages" -H "Authorization: $token")
printf '%s' "$knowledge_history" | python3 -c '
import json
import sys

messages = json.load(sys.stdin)["data"]
assistant_sources = [
    source
    for message in messages
    if message.get("role") == "assistant"
    for source in (message.get("sources") or [])
]
if not any(source.get("docName") == "人事制度.md" for source in assistant_sources):
    raise SystemExit("history API did not persist 人事制度.md")
print("knowledge-history: source=人事制度.md persisted=true")
'

stream_chat '请创建IT服务工单，标题是VPN无法连接，描述是远程办公时VPN连接失败，优先级为HIGH。' "$full_sse"
print_sse_summary 'approval-chat' "$full_sse"

request_id=$(python3 - "$full_sse" <<'PY'
import json
import sys
with open(sys.argv[1], encoding="utf-8") as stream:
    for line in stream:
        if line.startswith("data:"):
            try:
                payload = json.loads(line.split(":", 1)[1].strip())
            except json.JSONDecodeError:
                continue
            if isinstance(payload, dict) and payload.get("requestId"):
                print(payload["requestId"])
                break
PY
)
test -n "$request_id"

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

ticket_count=$(PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USERNAME" -d "$DB_NAME" -At \
  -c "SELECT COUNT(*) FROM t_it_service_ticket WHERE request_id = '$request_id' AND deleted = 0;")
echo "idempotency: requestId=$request_id ticketCount=$ticket_count"

stream_chat '帮我创建一个 VPN 无法连接的 IT 工单。' "$missing_sse"
print_sse_summary 'clarification-chat' "$missing_sse"
