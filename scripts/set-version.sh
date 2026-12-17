#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 ]] || [[ ! "$1" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Usage: $0 <X.Y.Z>" >&2
  exit 1
fi

VERSION="$1"
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

python3 - "$REPO_ROOT" "$VERSION" <<'PY'
import pathlib, re, sys

root = pathlib.Path(sys.argv[1])
version = sys.argv[2]

for rel in ["desktop/package.json", "desktop/src-tauri/tauri.conf.json", "frontend/package.json"]:
    p = root / rel
    text = p.read_text(encoding="utf-8")
    p.write_text(re.sub(r'"version"\s*:\s*"[^"]+"', f'"version": "{version}"', text, count=1), encoding="utf-8")

cargo = root / "desktop/src-tauri/Cargo.toml"
cargo.write_text(re.sub(r'(?m)^version = "[^"]+"', f'version = "{version}"', cargo.read_text(encoding="utf-8"), count=1), encoding="utf-8")

yml = root / "backend/src/main/resources/application-desktop.yml"
yml.write_text(re.sub(r'app-version:\s*\$\{APP_DESKTOP_VERSION:[^}]+\}', f'app-version: ${{APP_DESKTOP_VERSION:{version}}}', yml.read_text(encoding="utf-8"), count=1), encoding="utf-8")
PY

echo "Updated desktop application version to $VERSION across desktop, frontend, and backend."
