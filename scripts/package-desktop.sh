#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DESKTOP_DIR="$REPO_ROOT/desktop"

"$REPO_ROOT/scripts/build-frontend.sh"
"$REPO_ROOT/scripts/build-backend.sh"

OS_NAME="$(uname -s)"
DEBUG_FLAG=false
TARGET_ARGS=()

while [[ $# -gt 0 ]]; do
  case "$1" in
    --debug)
      DEBUG_FLAG=true
      shift
      ;;
    --target)
      TARGET_ARGS=("--target" "$2")
      shift 2
      ;;
    *)
      TARGET_ARGS+=("$1")
      shift
      ;;
  esac
done

echo "Building Tauri 2 desktop application for ${OS_NAME}..."
if [[ "$DEBUG_FLAG" == "true" ]]; then
  (cd "$DESKTOP_DIR" && npm run build:debug)
elif [[ "$OS_NAME" == "Linux" ]]; then
  (cd "$DESKTOP_DIR" && npm run tauri -- build --bundles deb,appimage ${TARGET_ARGS[@]+"${TARGET_ARGS[@]}"})
elif [[ "$OS_NAME" == "Darwin" ]]; then
  (cd "$DESKTOP_DIR" && npm run tauri -- build --bundles dmg,app ${TARGET_ARGS[@]+"${TARGET_ARGS[@]}"})
else
  (cd "$DESKTOP_DIR" && npm run build)
fi
