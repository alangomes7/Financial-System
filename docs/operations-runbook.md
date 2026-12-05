# Production operations runbook

This repository does not select a cloud provider or host. The procedures below define the application-side checks and a self-hosted Docker Compose backup starter. For managed PostgreSQL, use the provider's encrypted automated backups and point-in-time recovery, while retaining the restore drill and monitoring requirements here.

## Database and attachment backups & restore

`infrastructure/database/backup.sh` streams a PostgreSQL custom-format dump from the Compose `postgres` service, validates the archive (`pg_restore --list`), writes it atomically with `0600` permissions, and removes local dumps older than `BACKUP_RETENTION_DAYS` (`30` by default). It requires Bash, Docker Compose, and a running PostgreSQL service. Do not store production backups on the application host's root disk; set `BACKUP_DIR` to a mounted encrypted backup volume and configure an encrypted off-site copy with the storage provider.

Because uploaded expense attachments, reminder attachments, and WhatsApp Cloud API media binaries are stored on the private filesystem under `<APP_ATTACHMENTS_STORAGE_DIR>/<companyId>/` (not inside PostgreSQL), include `APP_ATTACHMENTS_STORAGE_DIR` in your encrypted backup and retention schedule alongside database dumps.

For a self-hosted Linux installation, install the service and timer as root after adjusting the service's user, checkout path, backup mount, and retention to the deployment:

```sh
sudo install -m 0644 infrastructure/database/financial-system-backup.service /etc/systemd/system/
sudo install -m 0644 infrastructure/database/financial-system-backup.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now financial-system-backup.timer
systemctl list-timers financial-system-backup.timer
```

The service account must be allowed to run Docker Compose, read the deployment's `.env`, and write only to the protected backup directory. Keep credentials out of command-line arguments and logs. Configure host/systemd alerting for failed `financial-system-backup.service` runs and monitor free space and backup age.

Run a recovery drill against a separate, disposable PostgreSQL service/instance, never the production database:

```sh
BACKUP_DIR=/var/backups/financial-system \
  bash infrastructure/database/restore-drill.sh \
  /var/backups/financial-system/financial-system-YYYYMMDDTHHMMSSZ.dump
```

The drill creates a uniquely named temporary database, restores the dump, confirms Flyway history is present, and drops the temporary database on exit. A successful restore drill verifies archive readability and schema restoration; the operator must also check representative record counts, attachment/media file availability under `APP_ATTACHMENTS_STORAGE_DIR`, and application startup on the isolated recovery environment. Run it at least quarterly and after backup, database, or migration changes. Record date, backup age, duration, result, and operator without copying restored personal or financial data into tickets.

Define and approve a recovery point objective (RPO) and recovery time objective (RTO) with the business owner. Verify the provider/backup target meets them; the local script alone does not provide off-site protection or point-in-time recovery.

See [`infrastructure/database`](../infrastructure/database/README.md) for script details.

## Health, monitoring, and logs

- Configure the load balancer/orchestrator liveness probe to `GET /actuator/health/liveness` and readiness probe to `GET /actuator/health/readiness`. Route traffic only when ready; restart only on failed liveness. `/api/v1/health` checks PostgreSQL and returns `503` when the database is unavailable.
- Keep actuator detail hidden (`show-details: never`) and expose health routes only on a private management network or through the approved ingress policy.
- Centralize structured ECS JSON stdout logs in the host/container log collector. Apply access controls, encryption in transit/at rest, retention/deletion schedules, and redaction for tokens, passwords, request bodies, personal data, and financial values.
- Alert on sustained readiness failure, elevated API 5xx/latency, database connection exhaustion, disk or backup-volume pressure, backup job failure/missed backup, failed restore drills, repeated auth/WhatsApp rate-limit throttling, and failed/ambiguous WhatsApp outbox or webhook events (`whatsapp_messages` where `status = 'FAILED'` or `ambiguous_outcome = true`; `whatsapp_webhook_events` where `processing_error IS NOT NULL`).
- The application emits structured console logs and does not configure a vendor-specific collector or alert destination; provision these in the deployment platform.

## Configuration and secrets

Use the deployment secret manager for:

- **Database & core API:** `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `APP_AUTH_JWT_SECRET`, `SERVER_PORT`, `SPRING_PROFILES_ACTIVE=production`, `APP_CORS_ALLOWED_ORIGINS`, `NEXT_PUBLIC_API_URL`.
- **Admin bootstrap (initial provisioning only):** `APP_BOOTSTRAP_SYSTEM_ADMIN_ENV_ENABLED`, `APP_BOOTSTRAP_SYSTEM_ADMIN_EMAIL`, `APP_BOOTSTRAP_SYSTEM_ADMIN_NAME`, `APP_BOOTSTRAP_SYSTEM_ADMIN_PASSWORD`. Never leave `dev@financial.com` active in production (`verifyProductionSafety()` blocks startup).
- **Private file storage:** `APP_ATTACHMENTS_STORAGE_DIR` (persistent encrypted volume).
- **WhatsApp Cloud API:** `APP_WHATSAPP_TOKEN_ENCRYPTION_KEY`, `APP_WHATSAPP_META_APP_ID`, `APP_WHATSAPP_META_APP_SECRET`, `APP_WHATSAPP_EMBEDDED_SIGNUP_CONFIG_ID`, `APP_WHATSAPP_REDIRECT_URI`, `APP_WHATSAPP_WEBHOOK_VERIFY_TOKEN` (and `WHATSAPP_*` if using legacy reminder webhooks). See [WhatsApp Integration](whatsapp-integration.md).

Generate separate secrets per environment, keep API docs disabled (`production` profile disables Swagger/OpenAPI by default), and never copy production secrets into `.env.example`, build logs, shell history, or incident tickets.

## Deployment and rollback

1. Review the release diff and migration SQL. Ensure both the database backup and attachment storage backup are recent and the last restore drill passed.
2. Apply the release to staging with the same PostgreSQL major version (`17`), `production` profile, ingress headers, secret delivery, and representative data volume. Run Flyway migrations and smoke-test readiness and critical financial workflows.
3. For production, deploy the immutable application build, then run migrations using the release process. Prefer backward-compatible expand/migrate/contract changes so old and new app versions can overlap. Monitor readiness, errors, database connections, and financial workflow smoke checks.
4. If application behavior regresses, route traffic back to the prior application artifact and preserve logs/metrics. Do not automatically reverse database migrations or restore a database for an application-only rollback.
5. If a migration or data change requires recovery, stop writes, page the incident lead and database operator, preserve the current database for forensics, and restore to a separate instance from the approved point. Validate integrity and business-owner sign-off before switching traffic. Record any accepted data loss against the approved RPO.
6. Communicate service status and next update time to users through the approved support channel. Record release ID, operators, timeline, and actions in the incident record.

## Support and incident response

- **Intake:** support records time, affected workflow, user impact, safe correlation/request ID, and urgency. Do not request passwords, tokens, full payment details, or unnecessary personal data.
- **Triage:** on-call owner classifies severity, assigns an incident lead, database operator, and communications owner as needed, and opens a restricted incident record.
- **Containment:** prioritize stopping unauthorized access, duplicate financial posting, data corruption, or ongoing data loss. Revoke compromised credentials/sessions and restrict affected routes or integrations where needed. Preserve audit events and logs before rotating or restarting components.
- **Recovery:** restore service from a known-good application/database state, validate balances/reconciliations and external integrations, and obtain business-owner approval before resuming financial writes.
- **Privacy/security event:** promptly involve the organization's security/privacy lead and LGPD counsel/DPO. They determine investigation, regulator/data-subject notification duties, timing, and evidence preservation; this runbook does not determine legal obligations.
- **Closeout:** document impact, timeline, root cause, recovery point, decisions, and follow-up owners/dates. Review the incident and test resulting fixes, alerts, and restore procedures.

Before go-live, name the support/on-call contacts, escalation path, communication channel, service hours, and business-approved severity/RPO/RTO targets. Store those organization-specific contacts in the restricted operations system, not this public repository.

## Migration verification

CI's backend `./mvnw verify` runs integration tests with Testcontainers `postgres:17-alpine` and applies Flyway migrations (`V1`–`V30`). Keep that image aligned with production's PostgreSQL major version. Before release, deploy the exact migration set to staging using a recent sanitized production-shaped snapshot or representative synthetic data; inspect duration, locks, row counts, and application compatibility. Keep applied migrations immutable and use a forward fix for production schema changes.

See [Deployment Guide](DEPLOYMENT.md) and [Production Security Checklist](production-security.md).
