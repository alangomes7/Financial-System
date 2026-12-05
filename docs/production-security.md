# Production security release checklist

## Enforced by the application and CI

- Activate the Spring `production` profile (`SPRING_PROFILES_ACTIVE=production`) and expose the backend only through a trusted TLS ingress/load balancer. The production profile requires explicit HTTPS CORS origins and HTTPS requests (`app.security.require-https=true`); the ingress must set `Forwarded` or `X-Forwarded-Proto` correctly (`server.forward-headers-strategy: framework`). Verify the public endpoint redirects or rejects HTTP and returns HSTS.
- `SystemAdminBootstrapRunner` runs `SystemAdminBootstrapService.verifyProductionSafety()` in the `production` profile and refuses startup if an active `dev@financial.com` development account (from `V26`) exists. Provision the initial `SYSTEM_ADMINISTRATOR` via interactive CLI (`--app.bootstrap.system-admin=true`) or `APP_BOOTSTRAP_SYSTEM_ADMIN_ENV_ENABLED=true` / `APP_BOOTSTRAP_SYSTEM_ADMIN_*` environment variables, never hardcoded defaults.
- `DatabasePasswordConfiguration` refuses startup if `spring.datasource.password` (`DB_PASSWORD`) is blank. Keep database, `APP_AUTH_JWT_SECRET`, `APP_WHATSAPP_TOKEN_ENCRYPTION_KEY`, `APP_WHATSAPP_META_APP_SECRET`, webhook verify tokens, and mail credentials in the deployment secret manager. Use unique randomly generated keys per environment and maintain an incident rotation plan.
- CI (`.github/workflows/ci.yml`) runs Gitleaks, GitHub dependency review on pull requests, and a Trivy scan (`HIGH,CRITICAL`) of the PostgreSQL `postgres:17-alpine` image configured in Compose. Dependabot checks Maven, npm, and GitHub Actions weekly.

## Release review required

- Confirm the ingress enforces TLS 1.2 or later, redirects HTTP to HTTPS, and does not trust forwarding headers from untrusted clients. Keep the backend and PostgreSQL network-private.
- Confirm `APP_CORS_ALLOWED_ORIGINS` contains only HTTPS origins controlled by the organization. Keep SpringDoc/Swagger UI disabled (`springdoc.api-docs.enabled: false`, `springdoc.swagger-ui.enabled: false` in `application-production.yml`).
- Verify the two-account security boundary (`SYSTEM_ADMINISTRATOR` limited to `/api/v1/admin/companies/**` and `403` on company operational endpoints; `COMPANY` restricted to tenant-owned operational endpoints, deriving `companyId` strictly from the verified JWT and rejecting cross-tenant access on reads, writes, attachments, exports, WhatsApp media, and background jobs).
- Verify WhatsApp Cloud API webhook signature validation (`X-Hub-Signature-256` against raw request bytes) is active on `/api/v1/whatsapp/webhook` (and `/api/v1/webhooks/whatsapp` if enabled) and that `APP_WHATSAPP_TOKEN_ENCRYPTION_KEY` is backed up in a vault.
- Review access/retention policy, data subject request and deletion processes, lawful basis, consent/opt-out handling, processor agreements, breach response, and cross-border transfers with the organization's LGPD counsel or data protection officer. This repository cannot establish legal compliance.
- Run a production dependency scan against resolved Maven and npm lockfiles and scan every deployed application image. The repository currently has no backend/frontend application Dockerfile, so CI scans the PostgreSQL image only.
- Inspect production logging and monitoring destinations to ensure request bodies, credentials, tokens, personal data, financial records, and uploaded content are not collected.
- Configure encrypted backups, restricted access, tested restores, retention windows, and deletion of private attachment and WhatsApp media files alongside database backups (`<APP_ATTACHMENTS_STORAGE_DIR>/<companyId>/`).

See [Security Overview](SECURITY.md), [Operations Runbook](operations-runbook.md), and [WhatsApp Integration](whatsapp-integration.md).
