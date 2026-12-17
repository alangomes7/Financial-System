#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FRONTEND_DIR="$REPO_ROOT/frontend"

echo "Building Next.js static desktop export..."
(cd "$FRONTEND_DIR" && NEXT_DESKTOP_EXPORT=true npm run build:desktop)

if [[ ! -f "$FRONTEND_DIR/out/index.html" ]]; then
  echo "Error: expected static export entry point not found at $FRONTEND_DIR/out/index.html" >&2
  exit 1
fi

echo "Static frontend export ready at $FRONTEND_DIR/out"
