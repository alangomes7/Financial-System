#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JAVA_BIN="$REPO_ROOT/desktop/src-tauri/resources/jre/bin/java"
BACKEND_JAR="$REPO_ROOT/desktop/src-tauri/resources/backend/financial-backend.jar"

if [[ ! -x "$JAVA_BIN" ]]; then
  echo "Error: bundled JRE not found at $JAVA_BIN. Run ./scripts/build-backend.sh first." >&2
  exit 1
fi
if [[ ! -f "$BACKEND_JAR" ]]; then
  echo "Error: bundled backend JAR not found at $BACKEND_JAR. Run ./scripts/build-backend.sh first." >&2
  exit 1
fi

TMP_DIR="$(mktemp -d)"
BACKEND_PID=""

cleanup() {
  if [[ -n "$BACKEND_PID" ]] && kill -0 "$BACKEND_PID" 2>/dev/null; then
    kill "$BACKEND_PID" 2>/dev/null || true
    wait "$BACKEND_PID" 2>/dev/null || true
  fi
  rm -rf "$TMP_DIR"
}
trap cleanup EXIT

PORT="$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1]); s.close()')"
API_TOKEN="$(python3 -c 'import secrets; print(secrets.token_hex(32))')"
BASE_URL="http://127.0.0.1:${PORT}"

SPRING_PROFILES_ACTIVE=desktop \
SERVER_ADDRESS=127.0.0.1 \
SERVER_PORT="$PORT" \
APP_DESKTOP_DB_PATH="$TMP_DIR/database/financial.db" \
APP_DESKTOP_BACKUPS_DIR="$TMP_DIR/backups" \
APP_DESKTOP_API_TOKEN="$API_TOKEN" \
APP_AUTH_JWT_SECRET="MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=" \
APP_WHATSAPP_ENCRYPTION_KEY="MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=" \
"$JAVA_BIN" --enable-native-access=ALL-UNNAMED -Xms64m -Xmx512m -jar "$BACKEND_JAR" \
  >"$TMP_DIR/backend.log" 2>&1 &
BACKEND_PID=$!

echo "Waiting for bundled desktop backend on $BASE_URL ..."
HEALTHY=false
for _ in $(seq 1 90); do
  if ! kill -0 "$BACKEND_PID" 2>/dev/null; then
    echo "Bundled backend exited unexpectedly:" >&2
    tail -n 40 "$TMP_DIR/backend.log" >&2 || true
    exit 1
  fi
  if curl -fsS "$BASE_URL/actuator/health" | grep -q '"UP"'; then
    HEALTHY=true
    break
  fi
  sleep 0.5
done

if [[ "$HEALTHY" != "true" ]]; then
  echo "Timed out waiting for /actuator/health" >&2
  tail -n 40 "$TMP_DIR/backend.log" >&2 || true
  exit 1
fi

UNAUTH_CODE="$(curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/api/desktop/status")"
if [[ "$UNAUTH_CODE" != "401" ]]; then
  echo "Expected 401 without X-Desktop-Token, got $UNAUTH_CODE" >&2
  exit 1
fi

STATUS_JSON="$(curl -fsS -H "X-Desktop-Token: $API_TOKEN" "$BASE_URL/api/desktop/status")"
echo "$STATUS_JSON" | grep -q '"SQLITE"'

SETUP_BEFORE="$(curl -fsS -H "X-Desktop-Token: $API_TOKEN" "$BASE_URL/api/desktop/setup/status")"
echo "$SETUP_BEFORE" | grep -q '"initialized":false'

INIT_PAYLOAD='{"taxIdentifier":"11222333000181","name":"Smoke Test Store","email":"store@smoke.local","accountEmail":"owner@smoke.local","accountPassword":"SmokePassword123!","timezone":"America/Sao_Paulo"}'
AUTH_JSON="$(curl -fsS -X POST -H "X-Desktop-Token: $API_TOKEN" -H "Content-Type: application/json" -d "$INIT_PAYLOAD" "$BASE_URL/api/desktop/setup/initialize")"
ACCESS_TOKEN="$(python3 -c 'import json,sys; print(json.load(sys.stdin)["accessToken"])' <<<"$AUTH_JSON")"

DUP_CODE="$(curl -s -o /dev/null -w '%{http_code}' -X POST -H "X-Desktop-Token: $API_TOKEN" -H "Content-Type: application/json" -d "$INIT_PAYLOAD" "$BASE_URL/api/desktop/setup/initialize")"
if [[ "$DUP_CODE" != "409" ]]; then
  echo "Expected 409 on duplicate initialize, got $DUP_CODE" >&2
  exit 1
fi

BACKUP_JSON="$(curl -fsS -X POST -H "X-Desktop-Token: $API_TOKEN" -H "Authorization: Bearer $ACCESS_TOKEN" -H "Content-Type: application/json" -d '{}' "$BASE_URL/api/desktop/backups")"
BACKUP_PATH="$(python3 -c 'import json,sys; print(json.load(sys.stdin)["filePath"])' <<<"$BACKUP_JSON")"
test -f "$BACKUP_PATH"

INSPECT_PAYLOAD="$(python3 -c 'import json,sys; print(json.dumps({"filePath": sys.argv[1]}))' "$BACKUP_PATH")"
INSPECT_JSON="$(curl -fsS -X POST -H "X-Desktop-Token: $API_TOKEN" -H "Authorization: Bearer $ACCESS_TOKEN" -H "Content-Type: application/json" -d "$INSPECT_PAYLOAD" "$BASE_URL/api/desktop/backups/inspect")"
echo "$INSPECT_JSON" | grep -q '"compatible":true'

SHUTDOWN_CODE="$(curl -s -o /dev/null -w '%{http_code}' -X POST -H "X-Desktop-Token: $API_TOKEN" "$BASE_URL/api/desktop/shutdown")"
if [[ "$SHUTDOWN_CODE" != "202" ]]; then
  echo "Expected 202 from /api/desktop/shutdown, got $SHUTDOWN_CODE" >&2
  exit 1
fi

for _ in $(seq 1 30); do
  if ! kill -0 "$BACKEND_PID" 2>/dev/null; then
    wait "$BACKEND_PID" || true
    BACKEND_PID=""
    echo "DESKTOP_SMOKE_PASS port=$PORT"
    exit 0
  fi
  sleep 0.5
done

echo "Bundled backend did not exit gracefully within 15s" >&2
exit 1
