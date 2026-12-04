# Production security release checklist

## Enforced by the application and CI

- Activate the Spring `production` profile and expose the backend only through a trusted TLS ingress/load balancer. The production profile requires explicit CORS origins and HTTPS requests; the ingress must set `Forwarded` or `X-Forwarded-Proto` correctly. Verify the public endpoint redirects or rejects HTTP and returns HSTS.
- `SystemAdminBootstrapRunner` runs `SystemAdminBootstrapService.verifyProductionSafety()` in the `production` profile and refuses startup if an active legacy `dev@financial.com` development account exists. Provision the initial `SYSTEM_ADMINISTRATOR` via `APP_BOOTSTRAP_SYSTEM_ADMIN_*` environment variables or secure bootstrap flags, never hardcoded defaults.
- Keep database, JWT signing, and mail credentials in the deployment secret manager. Use a unique randomly generated JWT key per environment and rotate it under an incident plan.
- CI runs Gitleaks, GitHub dependency review for pull requests, and a Trivy scan of the PostgreSQL image configured in Compose. Dependabot checks Maven, npm, and GitHub Actions weekly.

## Release review required

- Confirm the ingress enforces TLS 1.2 or later, redirects HTTP to HTTPS, and does not trust forwarding headers from untrusted clients. Keep the backend network-private.
- Confirm the production CORS allowlist contains only HTTPS origins controlled by the organization. Keep API docs disabled unless an approved operator access path is configured.
- Verify the two-account security boundary (`SYSTEM_ADMINISTRATOR` limited to `/api/v1/admin/companies/**` and `403` on company operational endpoints; `COMPANY` restricted to tenant-owned operational endpoints, deriving `companyId` strictly from the verified JWT and rejecting cross-tenant access on reads, writes, attachments, exports, and background jobs).
- Review access/retention policy, data subject request and deletion processes, lawful basis, consent where applicable, processor agreements, breach response, and cross-border transfers with the organization's LGPD counsel or data protection officer. This repository cannot establish legal compliance.
- Run a production dependency scan against resolved Maven and npm lockfiles and scan every deployed application image. The repository currently has no backend/frontend application Dockerfile, so CI scans the PostgreSQL image only.
- Inspect production logging and monitoring destinations to ensure request bodies, credentials, tokens, personal data, financial records, and uploaded content are not collected. The application avoids logging credentials in its auth paths; infrastructure access logs still need review.
- Configure backup encryption, restricted access, tested restore, retention windows, and deletion of attachment files alongside their metadata (attachments are partitioned per company directory under `<storage-dir>/<companyId>/`).
