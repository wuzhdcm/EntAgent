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

datasets=$(curl -fsS "$BASE_URL/admin/rag-evaluations/datasets" -H "Authorization: $token")
dataset_id=$(printf '%s' "$datasets" | json_value "value['data'][0]['id']")
case_count=$(printf '%s' "$datasets" | json_value "value['data'][0]['caseCount']")
echo "dataset: id=$dataset_id caseCount=$case_count"

run_eval() {
  curl -fsS -X POST "$BASE_URL/admin/rag-evaluations/runs" \
    -H "Authorization: $token" -H 'Content-Type: application/json' -d "$1"
}

baseline_payload=$(printf '{
  "datasetId":"%s","name":"strict-audit-vector","mode":"MOCK",
  "retrievalMode":"VECTOR_ONLY","topK":3,"rrfK":20,
  "vectorWeight":1.0,"keywordWeight":1.0,"rerankThreshold":0.0,
  "sourceDiversityEnabled":false,"maxChunksPerDocument":2
}' "$dataset_id")
baseline=$(run_eval "$baseline_payload")
baseline_id=$(printf '%s' "$baseline" | json_value "value['data']['id']")
baseline_recall=$(printf '%s' "$baseline" | json_value "value['data']['metrics']['recallAtK']")
baseline_mrr=$(printf '%s' "$baseline" | json_value "value['data']['metrics']['mrr']")
echo "baseline: runId=$baseline_id recallAtK=$baseline_recall mrr=$baseline_mrr"

candidate_payload=$(printf '{
  "datasetId":"%s","name":"strict-audit-hybrid-diverse","mode":"MOCK",
  "retrievalMode":"HYBRID","topK":3,"rrfK":20,
  "vectorWeight":1.0,"keywordWeight":1.0,"rerankThreshold":0.0,
  "sourceDiversityEnabled":true,"maxChunksPerDocument":1
}' "$dataset_id")
candidate=$(run_eval "$candidate_payload")
candidate_id=$(printf '%s' "$candidate" | json_value "value['data']['id']")
candidate_recall=$(printf '%s' "$candidate" | json_value "value['data']['metrics']['recallAtK']")
candidate_mrr=$(printf '%s' "$candidate" | json_value "value['data']['metrics']['mrr']")
echo "candidate: runId=$candidate_id recallAtK=$candidate_recall mrr=$candidate_mrr"

comparison=$(curl -fsS \
  "$BASE_URL/admin/rag-evaluations/runs/compare?baselineRunId=$baseline_id&candidateRunId=$candidate_id" \
  -H "Authorization: $token")
recall_delta=$(printf '%s' "$comparison" | json_value "value['data']['metrics']['recallAtK']['delta']")
mrr_delta=$(printf '%s' "$comparison" | json_value "value['data']['metrics']['mrr']['delta']")
echo "comparison: recallAtKDelta=$recall_delta mrrDelta=$mrr_delta"

run_budget_eval() {
  local top_k=$1
  local payload
  payload=$(printf '{
    "datasetId":"%s","name":"resume-regression-hybrid-top%s","mode":"MOCK",
    "retrievalMode":"HYBRID","topK":%s,"rrfK":20,
    "vectorWeight":1.0,"keywordWeight":1.0,"rerankThreshold":0.0,
    "sourceDiversityEnabled":true,"maxChunksPerDocument":1
  }' "$dataset_id" "$top_k" "$top_k")
  run_eval "$payload"
}

top3=$(run_budget_eval 3)
top3_id=$(printf '%s' "$top3" | json_value "value['data']['id']")
top3_recall=$(printf '%s' "$top3" | json_value "value['data']['metrics']['recallAtK']")
top3_mrr=$(printf '%s' "$top3" | json_value "value['data']['metrics']['mrr']")
top3_source_hit=$(printf '%s' "$top3" | json_value "value['data']['metrics']['sourceHitRate']")
echo "budget-top3: runId=$top3_id recallAtK=$top3_recall mrr=$top3_mrr sourceHitRate=$top3_source_hit"

top5=$(run_budget_eval 5)
top5_id=$(printf '%s' "$top5" | json_value "value['data']['id']")
top5_recall=$(printf '%s' "$top5" | json_value "value['data']['metrics']['recallAtK']")
top5_mrr=$(printf '%s' "$top5" | json_value "value['data']['metrics']['mrr']")
top5_source_hit=$(printf '%s' "$top5" | json_value "value['data']['metrics']['sourceHitRate']")
echo "budget-top5: runId=$top5_id recallAtK=$top5_recall mrr=$top5_mrr sourceHitRate=$top5_source_hit"

stage_evidence=$(PGPASSWORD="$DB_PASSWORD" psql \
  -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USERNAME" -d "$DB_NAME" -At \
  -c "SELECT COUNT(*) || '|' || MIN(jsonb_array_length(detail_json->'executedStages'))
      FROM t_rag_eval_case_result
      WHERE run_id = '$candidate_id'
        AND detail_json ? 'executedStages';")
echo "database: resultsWithStages|minStageCount=$stage_evidence"
echo "evidence: mock regression only; Top3/Top5 is a recall-budget comparison, not a production-model metric."
