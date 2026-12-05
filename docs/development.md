# Development Setup

How to build and run the Financial Management System locally.

## 1. Prerequisites

Install:

| Tool | Version | Notes |
| --- | --- | --- |
| Git | any recent | |
| Docker Desktop (Windows/macOS) or Docker Engine + Compose v2 | recent | Runs PostgreSQL and Testcontainers integration tests |
| JDK | **25 (LTS)** | e.g., Eclipse Temurin 25. Set `JAVA_HOME`. Maven is provided by `mvnw` |
| Node.js | **24 LTS** | See `frontend/.nvmrc`. npm is bundled |

Verify:

```bash
git --version
docker compose version
java -version     # must report 25.x
node --version    # must report v24.x
```

## 2. Clone the repository

```bash
git clone <repository-url>
cd Financial-System
```

## 3. Environment configuration

Copy the example environment files:

```bash
cp .env.example .env
cp frontend/.env.example frontend/.env.local
```

On Windows PowerShell:

```powershell
Copy-Item .env.example .env
Copy-Item frontend\.env.example frontend\.env.local
```

Edit `.env` and set local-only values. `POSTGRES_PASSWORD` and `DB_PASSWORD` must match. Replace `APP_AUTH_JWT_SECRET` with a Base64-encoded random key of at least 32 bytes; generate one with `openssl rand -base64 32`, or in Windows PowerShell:

```powershell
[Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32))
```

Do not use production credentials locally. In production, inject database, JWT, and WhatsApp secrets through the deployment environment or a secret manager; never commit them to source control.

| Variable | Used by | Purpose |
| --- | --- | --- |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | Docker Compose | Database created on first start (`finance_db` / `finance_user` in `.env.example`) |
| `POSTGRES_PORT` | Docker Compose | Host port (bound to `127.0.0.1` only, default `5432`) |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Backend | JDBC connection (`jdbc:postgresql://localhost:5432/finance_db` in `.env.example`) |
| `SERVER_PORT` | Backend | HTTP port (default `8080`) |
| `APP_CORS_ALLOWED_ORIGINS` | Backend | Browser origins allowed to call `/api/**` |
| `APP_AUTH_JWT_SECRET` | Backend | Required Base64 signing key (at least 32 random bytes) |
| `APP_ATTACHMENTS_STORAGE_DIR` | Backend | Private per-company attachment & WhatsApp media directory (default `./storage/attachments`) |
| `APP_BOOTSTRAP_SYSTEM_ADMIN_ENV_ENABLED` | Backend | Set `true` to bootstrap an initial `SYSTEM_ADMINISTRATOR` from env when none exists |
| `APP_BOOTSTRAP_SYSTEM_ADMIN_EMAIL` | Backend | Initial `SYSTEM_ADMINISTRATOR` login email |
| `APP_BOOTSTRAP_SYSTEM_ADMIN_NAME` | Backend | Initial `SYSTEM_ADMINISTRATOR` display name |
| `APP_BOOTSTRAP_SYSTEM_ADMIN_PASSWORD` | Backend | Initial `SYSTEM_ADMINISTRATOR` password (12–256 chars) |
| `NEXT_PUBLIC_API_URL` | Frontend (`frontend/.env.local`) | Backend API base URL (default `http://localhost:8080/api/v1`) |

How configuration is loaded:

- **Docker Compose** reads the root `.env` automatically.
- **Backend** imports the root `.env` (`spring.config.import`) when started from `backend/` or the repository root. Values must be unquoted `KEY=value` lines. Real environment variables take precedence.
- **Frontend** (Next.js) only reads env files inside `frontend/`, hence `frontend/.env.local`.

`.env`, `.env.*` (except `.env.example`), and `frontend/.env.local` are git-ignored. Never commit them.

## 4. Start PostgreSQL

```bash
docker compose up -d --wait postgres
docker compose ps        # STATUS should show "(healthy)"
```

- Image: `postgres:17-alpine`, database time zone `America/Sao_Paulo`.
- Data is stored in the named volume `financial-system-postgres-data` and survives `docker compose down` / restarts.
- Health check: `pg_isready` every 10 s.
- Scripts in `infrastructure/database/init/` run only when the volume is first created.

Useful commands:

```bash
docker compose logs -f postgres                                    # logs
docker compose exec postgres psql -U finance_user -d finance_db    # SQL shell
docker compose stop                                                # stop, keep data
docker compose down -v                                             # DELETE all local data
```

## 5. Run the backend

Linux/macOS:

```bash
cd backend
./mvnw spring-boot:run
```

Windows PowerShell:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

On startup, Flyway automatically applies migrations `V1`–`V30` and Hibernate validates the schema (`ddl-auto: validate`). Verify health:

```bash
curl http://localhost:8080/api/v1/health
# {"status":"UP","database":"UP","timestamp":"..."}
curl http://localhost:8080/actuator/health
# {"status":"UP","groups":["liveness","readiness"]}
```

`/api/v1/health` returns HTTP `503` with `"database":"DOWN"` when PostgreSQL is unreachable.

## 6. Run the frontend

In another terminal:

```bash
cd frontend
npm ci
npm run dev
```

Open `http://localhost:3000`. Unauthenticated users are redirected to `/login` (`COMPANY` workspace) or can navigate to `/admin/login` (`SYSTEM_ADMINISTRATOR` workspace).

### Local logins and `SYSTEM_ADMINISTRATOR` provisioning

There is **no** seeded `COMPANY` account in Flyway migrations. Create company accounts after signing in as a `SYSTEM_ADMINISTRATOR`:

- **Local development seed (`V26`):** `V26__Seed_development_system_admin.sql` seeds a local-only `SYSTEM_ADMINISTRATOR` (`dev@financial.com`) when Flyway migrates a local database. In the `production` profile, `SystemAdminBootstrapService.verifyProductionSafety()` refuses startup if an active `dev@financial.com` account exists.
- **Interactive CLI / env bootstrap (recommended for clean or staging/prod setups):**
  ```powershell
  cd backend
  .\mvnw.cmd package -DskipTests
  java -jar target\backend-0.0.1-SNAPSHOT.jar --spring.main.web-application-type=none --app.bootstrap.system-admin=true
  ```
  Or set `APP_BOOTSTRAP_SYSTEM_ADMIN_ENV_ENABLED=true` with `APP_BOOTSTRAP_SYSTEM_ADMIN_EMAIL`, `APP_BOOTSTRAP_SYSTEM_ADMIN_NAME`, and `APP_BOOTSTRAP_SYSTEM_ADMIN_PASSWORD` (12–256 chars) for one-time non-interactive creation when no `SYSTEM_ADMINISTRATOR` exists.
- **Provisioning a `COMPANY` account:** Sign in at `/admin/login`, open `/admin/companies`, and create a company (with its email and initial password of at least 12 characters). Then sign in as that company at `/login` to open the financial dashboard at `/`.

| Service | URL |
| --- | --- |
| Frontend | `http://localhost:3000` |
| Backend | `http://localhost:8080` |
| API base path | `/api/v1` |
| Swagger UI (non-production) | `http://localhost:8080/swagger-ui.html` |

## 7. Build and test

Backend (from `backend/`):

```bash
./mvnw verify          # Windows: .\mvnw.cmd verify
```

Runs unit tests and Testcontainers integration tests, formats code with `fmt-maven-plugin`, and packages `target/backend-0.0.1-SNAPSHOT.jar`. Integration tests start a `postgres:17-alpine` container via Testcontainers and require Docker.

### Backend test conventions

Backend console logs are emitted as ECS-formatted JSON, with root log level `INFO`.

- Name tests after the behavior under test; keep unit tests focused on one class and mock collaborators.
- Use Spring test slices (`@WebMvcTest`, JPA slices) when framework wiring is tested without a full context.
- Use `@SpringBootTest` with Testcontainers for full-application and PostgreSQL behavior.
- Targeted integration run:
  `.\mvnw.cmd test -Dtest=BackendApplicationTests,TenantIsolationIntegrationTest`
- Targeted WhatsApp & Sale PDF tests:
  `.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" surefire:test "-Dtest=br.com.financial.whatsapp.**.*Test,br.com.financial.sale.SaleDocumentPdfServiceTest"`

Frontend (from `frontend/`):

```bash
npm ci
npm run lint
npm run typecheck
npm test               # Vitest unit tests
npm run build          # production build
npm run test:e2e       # Playwright E2E tests (serves production build on port 3100)
```

## 8. Continuous integration

`.github/workflows/ci.yml` runs on pushes to `main` and pull requests:

| Job | What it checks |
| --- | --- |
| Secret scan | `gitleaks` scans git history for committed secrets |
| Dependency review | GitHub dependency review on pull requests |
| Trivy scan | Scans `postgres:17-alpine` for `HIGH`/`CRITICAL` vulnerabilities |
| Backend | JDK 25, `./mvnw -B -ntp verify` (unit + Testcontainers integration tests) |
| Frontend | Node 24, `npm ci`, `lint`, `typecheck`, `test`, `build` |
| Docker Compose | Starts PostgreSQL from `.env.example` and checks health + `America/Sao_Paulo` timezone |

## 9. Database migrations

Create a new Flyway migration for every schema change in `backend/src/main/resources/db/migration` (currently `V1`–`V30`). Never modify a migration that has already been applied in a shared or production database; add a new forward migration instead. See [Database](database.md).

## 10. Local integrations

Email (`APP_NOTIFICATIONS_EMAIL_ENABLED=false` by default) and WhatsApp credentials are optional for local development. When credentials are absent, endpoints report `serverConfigured: false` / `whatsappConfigured: false` honestly and never simulate delivery or send messages to real customers during tests.

### Multi-tenant WhatsApp Cloud API (`br.com.financial.whatsapp`)

The primary WhatsApp integration is tenant-scoped (`Graph API v24.0`), supports Meta Embedded Signup at `/dashboard/settings/integrations/whatsapp`, AES-256-GCM encrypted per-company tokens, private media/PDF sending (including `GET /api/v1/sales/{id}/pdf`), customer opt-in/24h window checks, Meta template sync, transactional outbox retries, and signed webhooks at `/api/v1/whatsapp/webhook` (and `/api/whatsapp/webhook`).

Key variables in `.env.example`: `APP_WHATSAPP_GRAPH_API_URL`, `APP_WHATSAPP_META_APP_ID`, `APP_WHATSAPP_META_APP_SECRET`, `APP_WHATSAPP_EMBEDDED_SIGNUP_CONFIG_ID`, `APP_WHATSAPP_REDIRECT_URI`, `APP_WHATSAPP_TOKEN_ENCRYPTION_KEY` (32-byte Base64 AES-256-GCM key), and `APP_WHATSAPP_WEBHOOK_VERIFY_TOKEN`. Locally, expose port `8080` over HTTPS with a tunnel (e.g., `ngrok`) and use a Meta test WABA/number. See [WhatsApp Integration](whatsapp-integration.md) for the full 19-variable table and setup walkthrough.

### Legacy reminder WhatsApp configuration (`br.com.financial.notification`)

The `/api/v1/reminders` workflow also retains compatibility support for global reminder Cloud API settings (`Graph API v21.0`):

| Variable | Purpose | Default / Example |
| --- | --- | --- |
| `WHATSAPP_API_URL` | Meta Graph API base URL | `https://graph.facebook.com/v21.0` |
| `WHATSAPP_ACCESS_TOKEN` | System User token for reminder sends | *(blank by default)* |
| `WHATSAPP_PHONE_NUMBER_ID` | Phone Number ID for legacy reminders | *(blank by default)* |
| `WHATSAPP_WEBHOOK_VERIFY_TOKEN` | Verification token for `GET /api/v1/webhooks/whatsapp` | *(optional)* |
| `WHATSAPP_APP_SECRET` | Meta App Secret for `X-Hub-Signature-256` on `POST /api/v1/webhooks/whatsapp` | *(optional)* |
| `WHATSAPP_DEFAULT_COUNTRY_CODE` | Default country code for 10/11-digit BR numbers | `55` |

When `WHATSAPP_*` variables are blank, `GET /api/v1/reminders/config` and `GET /api/v1/reminders/compose` return `whatsappConfigured: false`, and sending records `FAILED` in `reminders` and `reminder_delivery_attempts` with a clear configuration error.

## 11. Troubleshooting

### Database connection failure

- `docker compose ps` — verify `postgres` is running and `(healthy)`.
- Is port `5432` already in use? Change `POSTGRES_PORT` and the port in `DB_URL`.
- `DB_PASSWORD` must equal `POSTGRES_PASSWORD`. Changing `POSTGRES_PASSWORD` after the volume exists has **no effect**; either restore the original password or reset with `docker compose down -v`.
- Backend fails with `Could not resolve placeholder 'DB_PASSWORD'`: the root `.env` is missing or the backend was started from another directory.

### `JAVA_HOME` / wrong Java version

`mvnw` uses `JAVA_HOME` (or `java` on `PATH`). It must point to JDK 25.

### Backend integration tests are skipped

Docker is not running. Start Docker Desktop/Engine and re-run `./mvnw verify`.

### Turbopack: "node process exited before we could connect to it"

Turbopack runs CSS/Tailwind processing in helper Node processes. This error usually indicates a stale or unwritable `frontend/.next` directory. Stop `npm run dev`, delete `frontend/.next`, and retry. If it persists, check that antivirus/endpoint security is not blocking local Node connections.

### Migration failure

- Inspect Flyway logs.
- Verify migration naming (`V<num>__<Description>.sql`) and SQL syntax.
- Do not manually edit `flyway_schema_history` to hide a failed migration.

### CORS failure

- Confirm the frontend origin is listed in `APP_CORS_ALLOWED_ORIGINS`.
- Avoid wildcard origins (`*`) and ensure `production` uses `https://` origins only.

### WhatsApp or email failure

- Verify provider credentials (`APP_WHATSAPP_*` or `WHATSAPP_*`) and webhook signatures.
- Check Meta template approval, customer opt-in, and 24-hour customer service window rules.
- Inspect provider response IDs and error details without logging secrets.

## 12. Production readiness

See [Operations Runbook](operations-runbook.md) and [Deployment Guide](DEPLOYMENT.md) for backup scheduling, restore drills, monitoring, deployment/rollback, and incident-response procedures.
