#!/usr/bin/env bash
set -euo pipefail

# Exports only explicit, reproducible database scopes. Do not point this at private documents.
DB_HOST=${RAGENT_DB_HOST:-127.0.0.1}
DB_PORT=${RAGENT_DB_PORT:-5432}
DB_NAME=${RAGENT_DB_NAME:-ragent}
DB_USERNAME=${RAGENT_DB_USERNAME:-postgres}
DB_PASSWORD=${RAGENT_DB_PASSWORD:-postgres}
OUTPUT_DIR=${RAGENT_EVIDENCE_OUTPUT_DIR:-output/evidence/$(date +%Y%m%d-%H%M%S)}
DOC_IDS=${RAGENT_EVIDENCE_DOC_IDS:?Set comma-separated public document IDs to export ingestion evidence}
EVAL_RUN_IDS=${RAGENT_EVIDENCE_EVAL_RUN_IDS:?Set comma-separated evaluation run IDs to export regression evidence}
VECTOR_DIMENSION=${RAGENT_EVIDENCE_VECTOR_DIMENSION:?Set the configured rag.default.dimension used for this ingestion run}

if ! [[ "$DOC_IDS" =~ ^[0-9]+(,[0-9]+)*$ ]]; then
  echo "RAGENT_EVIDENCE_DOC_IDS must contain only comma-separated numeric IDs." >&2
  exit 2
fi
if ! [[ "$EVAL_RUN_IDS" =~ ^[0-9]+(,[0-9]+)*$ ]]; then
  echo "RAGENT_EVIDENCE_EVAL_RUN_IDS must contain only comma-separated numeric IDs." >&2
  exit 2
fi
if ! [[ "$VECTOR_DIMENSION" =~ ^[1-9][0-9]*$ ]]; then
  echo "RAGENT_EVIDENCE_VECTOR_DIMENSION must be a positive integer from the running configuration." >&2
  exit 2
fi

mkdir -p "$OUTPUT_DIR"
export PGPASSWORD="$DB_PASSWORD"

psql_csv() {
  local query=$1
  local target=$2
  psql -X -v ON_ERROR_STOP=1 -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USERNAME" -d "$DB_NAME" \
    --csv -c "$query" > "$OUTPUT_DIR/$target"
}

psql_csv "
SELECT DISTINCT kb.id AS knowledge_base_id, kb.name AS knowledge_base_name, kb.embedding_model,
       kb.collection_name, $VECTOR_DIMENSION AS configured_vector_dimension
FROM t_knowledge_base kb
JOIN t_knowledge_document d ON d.kb_id = kb.id
WHERE d.deleted = 0 AND d.id = ANY(string_to_array('$DOC_IDS', ',')::bigint[])
ORDER BY kb.id;" "vector-configuration.csv"

psql_csv "
WITH selected_documents AS (
  SELECT d.id, d.kb_id, d.doc_name, d.source_type, d.source_location, d.file_type, d.file_size,
         d.chunk_count, d.status
  FROM t_knowledge_document d
  WHERE d.deleted = 0 AND d.id = ANY(string_to_array('$DOC_IDS', ',')::bigint[])
), latest_log AS (
  SELECT DISTINCT ON (l.doc_id) l.doc_id, l.status AS log_status, l.extract_duration,
         l.chunk_duration, l.embed_duration, l.persist_duration, l.total_duration, l.chunk_count,
         l.start_time, l.end_time
  FROM t_knowledge_document_chunk_log l
  JOIN selected_documents d ON d.id = l.doc_id
  ORDER BY l.doc_id, l.create_time DESC
)
SELECT d.id AS document_id, d.kb_id, d.doc_name, d.source_type, d.source_location, d.file_type,
       d.file_size, d.status AS document_status, d.chunk_count AS document_chunk_count,
       COUNT(c.id) FILTER (WHERE c.deleted = 0) AS persisted_chunk_count,
       l.log_status, l.extract_duration, l.chunk_duration, l.embed_duration, l.persist_duration,
       l.total_duration, l.start_time, l.end_time
FROM selected_documents d
LEFT JOIN t_knowledge_chunk c ON c.doc_id = d.id
LEFT JOIN latest_log l ON l.doc_id = d.id
GROUP BY d.id, d.kb_id, d.doc_name, d.source_type, d.source_location, d.file_type, d.file_size,
         d.status, d.chunk_count, l.log_status, l.extract_duration, l.chunk_duration, l.embed_duration,
         l.persist_duration, l.total_duration, l.start_time, l.end_time
ORDER BY d.id;" "public-document-ingestion.csv"

psql_csv "
SELECT r.id AS run_id, r.name, r.mode, r.status,
       r.config_json ->> 'retrievalMode' AS retrieval_mode,
       r.config_json ->> 'topK' AS top_k,
       r.recall_at_k, r.mrr, r.source_hit_rate, r.intent_accuracy,
       r.tool_selection_accuracy, r.evidence_refusal_rate,
       r.average_latency_ms, r.p95_latency_ms, r.case_count, r.started_at, r.completed_at
FROM t_rag_eval_run r
WHERE r.deleted = 0 AND r.id = ANY(string_to_array('$EVAL_RUN_IDS', ',')::bigint[])
ORDER BY r.started_at;" "rag-topk-regression.csv"

psql_csv "
SELECT n.trace_id, n.duration_ms AS first_token_latency_ms, r.duration_ms AS total_duration_ms,
       r.status, r.start_time, r.end_time
FROM t_rag_trace_node n
JOIN t_rag_trace_run r ON r.trace_id = n.trace_id
WHERE n.deleted = 0 AND r.deleted = 0 AND n.node_type = 'USER_TTFT'
  AND r.status = 'SUCCESS'
ORDER BY r.start_time DESC;" "sse-first-token-samples.csv"

psql_csv "
WITH ttft AS (
  SELECT n.duration_ms
  FROM t_rag_trace_node n
  JOIN t_rag_trace_run r ON r.trace_id = n.trace_id
  WHERE n.deleted = 0 AND r.deleted = 0 AND n.node_type = 'USER_TTFT' AND r.status = 'SUCCESS'
)
SELECT COUNT(*) AS sample_count,
       percentile_cont(0.5) WITHIN GROUP (ORDER BY duration_ms) AS p50_first_token_latency_ms,
       percentile_cont(0.95) WITHIN GROUP (ORDER BY duration_ms) AS p95_first_token_latency_ms
FROM ttft;" "sse-first-token-summary.csv"

cat > "$OUTPUT_DIR/README.txt" <<EOF
Evidence export generated at $(date -Iseconds)
Public document IDs: $DOC_IDS
Evaluation run IDs: $EVAL_RUN_IDS
Configured vector dimension: $VECTOR_DIMENSION
The RAG regression data is Mock-mode unless the exported run configuration documents another supported mode.
The vector dimension is an explicit runtime configuration value; it is not inferred from a document row.
Do not put metrics into a resume until the corresponding CSV has been reviewed.
EOF

echo "Evidence exported to: $OUTPUT_DIR"
