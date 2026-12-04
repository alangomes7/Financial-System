#!/usr/bin/env bash
set -Eeuo pipefail

backup_file="${1:-}"
if [[ -z "$backup_file" || ! -f "$backup_file" ]]; then
  echo "Usage: $0 /path/to/financial-system-YYYYMMDDTHHMMSSZ.dump" >&2
  exit 2
fi

# Never restore this drill into the configured application database.
drill_db="financial_restore_drill_$(date -u +%Y%m%d%H%M%S)_$$"
cleanup() {
  docker compose exec -T postgres sh -c \
    'dropdb --if-exists --username="$POSTGRES_USER" "$1"' _ "$drill_db" >/dev/null
}
trap cleanup EXIT

docker compose exec -T postgres sh -c \
  'createdb --username="$POSTGRES_USER" "$1"' _ "$drill_db"
docker compose exec -T postgres sh -c \
  'pg_restore --exit-on-error --no-owner --username="$POSTGRES_USER" --dbname="$1"' \
  _ "$drill_db" < "$backup_file"

migration_count="$(docker compose exec -T postgres sh -c \
  'psql -At --username="$POSTGRES_USER" --dbname="$1" -c "SELECT count(*) FROM flyway_schema_history WHERE success"' \
  _ "$drill_db")"
if ! [[ "$migration_count" =~ ^[1-9][0-9]*$ ]]; then
  echo "Restore completed but Flyway migration history is missing or empty" >&2
  exit 1
fi

echo "Restore drill passed: restored $migration_count successful Flyway migrations into $drill_db"
