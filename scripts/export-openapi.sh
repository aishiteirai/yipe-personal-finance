#!/usr/bin/env bash
# Sobe o backend em memória numa porta temporária, baixa a especificação OpenAPI da API /api/v1
# e grava em frontend/src/api/openapi.json. Usado por `make api-types`.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
JAR="$ROOT/backend/target/yipe-finance-0.0.1-SNAPSHOT.jar"
PORT="${PORT:-18080}"
OUT="$ROOT/frontend/src/api/openapi.json"
TMP="$(mktemp -d)"
trap 'kill "$PID" 2>/dev/null || true; rm -rf "$TMP"' EXIT

[ -f "$JAR" ] || { echo "Jar não encontrado; rode make backend-build" >&2; exit 1; }

YIPE_USER=openapi YIPE_PASSWORD=openapi PORT="$PORT" \
  java -jar "$JAR" --spring.profiles.active=dev --spring.jpa.show-sql=false > "$TMP/server.log" 2>&1 &
PID=$!

for _ in $(seq 1 90); do
  curl -sf -o /dev/null "http://localhost:$PORT/login" && break
  kill -0 "$PID" 2>/dev/null || { cat "$TMP/server.log" >&2; exit 1; }
  sleep 1
done

# /v3/api-docs fica atrás do login das telas: faz login por formulário.
CSRF=$(curl -s -c "$TMP/c" "http://localhost:$PORT/login" | sed -n 's/.*name="_csrf" value="\([^"]*\)".*/\1/p' | head -1)
curl -s -b "$TMP/c" -c "$TMP/c" -o /dev/null \
  --data-urlencode "username=openapi" --data-urlencode "password=openapi" --data-urlencode "_csrf=$CSRF" \
  "http://localhost:$PORT/login"
curl -sf -b "$TMP/c" "http://localhost:$PORT/v3/api-docs" | python3 -m json.tool --indent 2 > "$OUT"
echo "OpenAPI gravado em ${OUT#$ROOT/}"
