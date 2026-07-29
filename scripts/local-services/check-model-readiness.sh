#!/usr/bin/env bash
set -euo pipefail

strict=false
if [[ "${1:-}" == "--strict" ]]; then
  strict=true
fi

env_file=${RAGENT_ENV_FILE:-/etc/ragent/ragent.env}
if [[ -r "$env_file" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$env_file"
  set +a
  echo "Environment file: readable=true"
elif [[ -e "$env_file" ]]; then
  echo "Environment file: readable=false"
else
  echo "Environment file: present=false"
fi

is_configured() {
  local name=$1
  [[ -n "${!name:-}" ]]
}

for name in BAILIAN_API_KEY SILICONFLOW_API_KEY AIHUBMIX_API_KEY; do
  if is_configured "$name"; then
    echo "$name: configured=true"
  else
    echo "$name: configured=false"
  fi
done

ollama_url=${OLLAMA_HOST:-http://127.0.0.1:11434}
local_chat_model=qwen3:8b-fp16
local_embedding_model=qwen3-embedding:8b-fp16
ollama_reachable=false
local_chat_ready=false
local_embedding_ready=false

if tags=$(curl -fsS --max-time 5 "$ollama_url/api/tags" 2>/dev/null); then
  ollama_reachable=true
  model_names=$(python3 -c 'import json,sys; print("\n".join(item.get("name", "") for item in json.load(sys.stdin).get("models", [])))' <<<"$tags")
  grep -Fxq "$local_chat_model" <<<"$model_names" && local_chat_ready=true
  grep -Fxq "$local_embedding_model" <<<"$model_names" && local_embedding_ready=true
fi

remote_chat_ready=false
remote_embedding_ready=false
if is_configured BAILIAN_API_KEY || is_configured SILICONFLOW_API_KEY || is_configured AIHUBMIX_API_KEY; then
  remote_chat_ready=true
fi
if is_configured SILICONFLOW_API_KEY || is_configured AIHUBMIX_API_KEY; then
  remote_embedding_ready=true
fi

chat_ready=$remote_chat_ready
embedding_ready=$remote_embedding_ready
[[ "$local_chat_ready" == true ]] && chat_ready=true
[[ "$local_embedding_ready" == true ]] && embedding_ready=true
overall_ready=false
if [[ "$chat_ready" == true && "$embedding_ready" == true ]]; then
  overall_ready=true
fi

if is_configured BAILIAN_API_KEY; then
  rerank_mode=Bailian
else
  rerank_mode="Noop fallback"
fi

echo "Ollama: reachable=$ollama_reachable"
echo "Ollama chat model ($local_chat_model): installed=$local_chat_ready"
echo "Ollama embedding model ($local_embedding_model): installed=$local_embedding_ready"
echo "Chat: ready=$chat_ready"
echo "Embedding: ready=$embedding_ready"
echo "Rerank: mode=$rerank_mode"
echo "Overall: ready=$overall_ready"

if [[ "$strict" == true && "$overall_ready" != true ]]; then
  exit 1
fi
