# Development and Deployment

## Local setup

Requirements: Java 25, Maven Wrapper (`backend/mvnw` / `backend/mvnw.cmd`), Node.js 24 LTS (`.nvmrc`), npm, and Docker with Compose v2.

```powershell
Copy-Item .env.example .env
docker compose up -d --wait postgres
cd backend
.\mvnw.cmd spring-boot:run       # Linux/macOS: ./mvnw spring-boot:run
cd ..\frontend
Copy-Item .env.example .env.local
npm ci
npm run dev
```

Flyway applies migrations `V1`–`V30` when the backend starts. Set `APP_AUTH_JWT_SECRET` to a random Base64 secret (at least 32 bytes). `V26__Seed_development_system_admin.sql` seeds `dev@financial.com` for local development only; for controlled provisioning or production, use the interactive CLI (`--app.bootstrap.system-admin=true`) or `APP_BOOTSTRAP_SYSTEM_ADMIN_ENV_ENABLED=true`. See [Development Setup](development.md) for detailed instructions.

## Production

Build the backend with `./mvnw package` (or `./mvnw verify`) and the frontend with `npm ci && npm run build`, then run them behind a trusted HTTPS ingress. Provide PostgreSQL 17 through a managed service or hardened host and set:

- `SPRING_PROFILES_ACTIVE=production`
- `APP_CORS_ALLOWED_ORIGINS` (explicit HTTPS frontend origins)
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- `APP_AUTH_JWT_SECRET`, `APP_AUTH_JWT_ISSUER`, access/refresh TTLs
- `APP_BOOTSTRAP_SYSTEM_ADMIN_*` (for initial `SYSTEM_ADMINISTRATOR` provisioning; `V26`'s `dev@financial.com` is blocked in `production`)
- `APP_ATTACHMENTS_STORAGE_DIR` (persistent private volume for expense attachments, reminder attachments, and WhatsApp media)
- `APP_WHATSAPP_*` (if enabling multi-tenant WhatsApp Cloud API; see [WhatsApp Integration](whatsapp-integration.md)) and optional `WHATSAPP_*` legacy reminder properties

No root application Dockerfile is currently present; Compose provisions PostgreSQL only, so application container images or host service units remain deployment-specific.

Expose only the frontend and HTTPS ingress publicly. Keep PostgreSQL and the backend private, use managed secrets, health probes (`/actuator/health/liveness`, `/actuator/health/readiness`), resource limits, log aggregation, and alerting. Back up PostgreSQL and `<APP_ATTACHMENTS_STORAGE_DIR>` together, and regularly run recovery tests following [Operations Runbook](operations-runbook.md) and [Production Security Checklist](production-security.md).
