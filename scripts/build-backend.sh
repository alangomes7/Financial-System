#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKEND_DIR="$REPO_ROOT/backend"
RESOURCES_DIR="$REPO_ROOT/desktop/src-tauri/resources"
BACKEND_OUT_DIR="$RESOURCES_DIR/backend"
JRE_OUT_DIR="$RESOURCES_DIR/jre"

echo "Building Spring Boot backend JAR..."
(cd "$BACKEND_DIR" && ./mvnw -B -DskipTests package)

JAR_FILE="$(find "$BACKEND_DIR/target" -maxdepth 1 -name 'backend-*.jar' ! -name '*.original' | head -n 1)"
if [[ -z "$JAR_FILE" ]]; then
  echo "Error: packaged backend JAR not found in $BACKEND_DIR/target" >&2
  exit 1
fi

mkdir -p "$BACKEND_OUT_DIR"
cp "$JAR_FILE" "$BACKEND_OUT_DIR/financial-backend.jar"
echo "Copied backend JAR to $BACKEND_OUT_DIR/financial-backend.jar"

JLINK_BIN="${JAVA_HOME:+$JAVA_HOME/bin/}jlink"
if ! command -v "$JLINK_BIN" >/dev/null 2>&1; then
  JLINK_BIN="$(command -v jlink || true)"
fi
if [[ -z "$JLINK_BIN" ]]; then
  echo "Error: jlink not found in PATH or JAVA_HOME" >&2
  exit 1
fi

rm -rf "$JRE_OUT_DIR"

MODULES="java.base,java.compiler,java.desktop,java.instrument,java.logging,java.management,java.naming,java.net.http,java.prefs,java.rmi,java.scripting,java.security.jgss,java.security.sasl,java.sql,java.transaction.xa,java.xml,jdk.crypto.ec,jdk.crypto.cryptoki,jdk.management,jdk.unsupported,jdk.zipfs"

echo "Generating bundled Java 25 runtime image via jlink..."
"$JLINK_BIN" \
  --add-modules "$MODULES" \
  --strip-debug \
  --no-man-pages \
  --no-header-files \
  --compress=zip-6 \
  --output "$JRE_OUT_DIR"

chmod +x "$JRE_OUT_DIR/bin/java"

echo "Bundled Java runtime ready at $JRE_OUT_DIR"
