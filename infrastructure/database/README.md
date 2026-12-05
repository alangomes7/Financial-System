# Database support files

| Path | Purpose |
| --- | --- |
| `init/01-database-settings.sql` | Sets PostgreSQL database timezone to `America/Sao_Paulo` on first volume creation (`/docker-entrypoint-initdb.d`) |
| `backup.sh` | Creates compressed custom-format `pg_dump` backups, verifies archives with `pg_restore --list`, sets `0600` permissions, and prunes backups older than `BACKUP_RETENTION_DAYS` (default `30`) |
| `restore-drill.sh` | Restores a dump into a temporary `financial_restore_drill_*` database, verifies `flyway_schema_history`, and drops the temporary database |
| `financial-system-backup.service` | Systemd oneshot unit running `backup.sh` |
| `financial-system-backup.timer` | Systemd daily timer (`02:30:00 UTC` with `RandomizedDelaySec=10m`) |

## Rules

- Scripts in `init/` run **only once**, when the `financial-system-postgres-data` Docker volume is created. Changing them has no effect on an existing volume.
- `init/` must contain only database-level settings. **Tables, indexes, and schema objects belong in Flyway migrations** inside `backend/src/main/resources/db/migration` (currently `V1`–`V30`).
- Never place real data, credentials, or dumps in this directory.

## Resetting the local database

This permanently deletes all local PostgreSQL data:

```bash
docker compose down -v
docker compose up -d --wait postgres
```

See [Database Design](../../docs/database.md), [Operations Runbook](../../docs/operations-runbook.md), and [`docker-compose.yml`](../../docker-compose.yml).
