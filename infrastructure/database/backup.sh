#!/usr/bin/env bash
set -Eeuo pipefail

# Run from the repository root. docker compose reads the root .env file.
backup_dir="${BACKUP_DIR:-${XDG_STATE_HOME:-$HOME/.local/state}/financial-system/backups}"
retention_days="${BACKUP_RETENTION_DAYS:-30}"

if ! [[ "$retention_days" =~ ^[1-9][0-9]*$ ]]; then
  echo "BACKUP_RETENTION_DAYS must be a positive integer" >&2
  exit 2
fi

mkdir -p "$backup_dir"
chmod 700 "$backup_dir"
timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
final_file="$backup_dir/financial-system-${timestamp}.dump"
temporary_file="$(mktemp "$backup_dir/.financial-system-${timestamp}.XXXXXX")"
trap 'rm -f "$temporary_file"' EXIT

docker compose exec -T postgres sh -c \
  'pg_dump --format=custom --no-owner --username="$POSTGRES_USER" "$POSTGRES_DB"' \
  > "$temporary_file"

if [[ ! -s "$temporary_file" ]]; then
  echo "PostgreSQL produced an empty backup" >&2
  exit 1
fi

# Validate the archive before publishing it as a completed backup.
docker compose exec -T postgres pg_restore --list < "$temporary_file" >/dev/null
chmod 600 "$temporary_file"
mv "$temporary_file" "$final_file"
find "$backup_dir" -maxdepth 1 -type f -name 'financial-system-*.dump' \
  -mtime "+$retention_days" -delete
trap - EXIT
printf 'Backup completed: %s\n' "$final_file"
