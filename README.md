# Financial Management System

A multi-company modular monolith for managing Brazilian business financial operations with strict tenant isolation. It centralizes customers (CRM/business records only), simplified products, sales, installments, accounts receivable, expenses, accounts payable, payments, cash-flow tracking, payment reminders, tenant-scoped WhatsApp Cloud API messaging, and financial exports in one hosted application.

Each company operates in an isolated tenant workspace through a dedicated `COMPANY` account, while platform operators use a separate `SYSTEM_ADMINISTRATOR` account to create, update, activate/deactivate, and reset credentials for company accounts without accessing company operational data.

## Project status

**Stage:** Implemented operational multi-company platform (commercial SaaS billing, subscriptions, trials, and plan entitlements remain planned).  
**Scope:** Multi-company tenant isolation, Brazilian Portuguese (`pt-BR`) UI, BRL currency (`NUMERIC`/`BigDecimal`), `America/Sao_Paulo` timezone, non-fiscal sale receipt PDFs, payment reminders, and Meta WhatsApp Cloud API integration.

> **Out of scope / removed modules:** Official CLT payroll (`folha`), internal payroll statements, customer negotiations, and standalone supplier management UI/REST CRUD are not part of the active application.

## Key decisions

| Area | Decision |
| --- | --- |
| Business model | Multi-company SaaS foundation (`SYSTEM_ADMINISTRATOR` + `COMPANY` accounts; commercial billing planned) |
| Architecture | Spring Boot modular monolith + Next.js App Router frontend |
| Frontend | Next.js `16.4.3`, React `19.3.0`, TypeScript `5`, Tailwind CSS `4`, `react-toastify`, native `fetch`, custom `validation.ts` |
| Backend | Java `25` (LTS) and Spring Boot `4.1.2` (`@EnableScheduling`, `@EnableAsync`) |
| Database & migrations | PostgreSQL `17-alpine`, Spring Data JPA / Hibernate (`ddl-auto: validate`), Flyway (`V1`–`V30`) |
| API & docs | Versioned REST API (`/api/v1`), SpringDoc OpenAPI `3.2.0` (disabled in `production`) |
| Authentication & security | Spring Security, stateless HS256 JWT with session (`sid`) revocation check, Argon2id password hashing |
| Exports & PDFs | Apache POI `5.4.1` (XLSX), CSV, and in-house `SimplePdf` (reports & non-fiscal sale receipt PDFs) |
| Notifications & messaging | Payment reminders + multi-tenant Meta WhatsApp Business Platform Cloud API (`v24.0`) + legacy reminder webhook (`v21.0`) |
| Infrastructure & CI | Docker Compose (PostgreSQL), GitHub Actions (`gitleaks`, `dependency-review`, `trivy`, backend `verify`, frontend checks) |
| Localization | Brazilian Portuguese (`pt-BR`), `BRL`, `DD/MM/YYYY`, `America/Sao_Paulo` |

## Implemented capabilities

- **Platform administration (`SYSTEM_ADMINISTRATOR`):** Dedicated `/admin/login` and `/admin/companies` workspace to create, edit, activate, deactivate, and reset passwords for company accounts.
- **Dashboard (`/`):** Current reconciled receivable and payable balances, combined overdue balance, estimated cash position (`opening balances + all-time net posted cash movement`), and date-filtered cash-flow summaries by method and cash account.
- **Company settings (`/settings`):** Company profile, currency, timezone, and contact details used on documents, plus navigation to WhatsApp Cloud API settings.
- **Customers (`/customers`):** Internal CRM records (`colaborador`, CPF, RG, Google Drive email, contact phone, address, optional `ctf` and `criatorio`) with reminder history; customers cannot authenticate.
- **Products (`/products`):** Simplified catalog (`name`, `quantity`, `price`, `active` per Flyway `V27`); backend also exposes `/api/v1/products/{id}/movements` and `/api/v1/products/invoice-lines` endpoints.
- **Sales & receivables (`/sales`, `/sales/[id]/documento`, `/receivables`):** Draft/confirm/cancel sales, multi-item lines with item and sale discounts, additional charges, installment schedules, inline unpaid installment balance adjustments (`PUT /api/v1/sales/{id}/installments`), printable non-fiscal receipt and backend PDF download (`GET /api/v1/sales/{id}/pdf`), partial/full payments, cancellations, and write-offs.
- **Expenses & payables (`/expenses`, `/payables`):** Expense categories, one-off and recurring expenses (`WEEKLY` to `YEARLY`), linked accounts payable, private per-company file attachments (`PDF`, `PNG`, `JPG`, `WEBP`, `CSV`, `XLSX`), and payable settlements.
- **Payments & cash accounts (`/payments`):** Cash accounts with opening balances, posted receipts/disbursements with `Idempotency-Key`, reversals, refunds, cash-flow summaries, and balance reconciliation.
- **Payment reminders (`/reminders`):** Scheduled/manual reminders, WhatsApp reminder composer with attachments, delivery attempt logs, and legacy webhook tracking (`/api/v1/webhooks/whatsapp`).
- **Multi-tenant WhatsApp Cloud API (`/dashboard/settings/integrations/whatsapp`):** Per-company Meta Embedded Signup, AES-256-GCM encrypted token storage, private media uploads (`application/pdf`, `image/jpeg`, `image/png`), direct sale PDF delivery via `WhatsAppSalePort`, customer opt-in/opt-out and 24-hour customer service window enforcement, approved Meta templates, transactional outbox retries with ambiguous-timeout duplicate protection, and raw-body HMAC-SHA256 webhooks (`/api/v1/whatsapp/webhook`). See [WhatsApp Cloud API Integration](docs/whatsapp-integration.md).
- **Reports & exports (`/reports`):** PDF, XLSX, and CSV exports (`RECEIVABLES`, `PAYABLES`, `INCOME_EXPENSE`, `CASH_FLOW`, `SALES`, `CUSTOMERS_SUPPLIERS`).
- **Backend fiscal birds API:** `/api/v1/fiscal/birds` CRUD (backend API only; no frontend UI or NF-e emission).
- **Audit & operations:** `audit_events` trail, `/api/v1/health`, Actuator liveness/readiness probes, rate limiting on auth and WhatsApp mutating endpoints, and database backup/restore scripts.

## Repository structure

```text
Financial-System/
├── frontend/                              # Next.js 16 App Router application
├── backend/                               # Spring Boot 4.1.2 modular monolith (br.com.financial)
├── infrastructure/
│   ├── database/                          # Postgres init scripts, backup.sh, restore-drill.sh, systemd units
│   └── docker/                            # Container notes (root docker-compose.yml runs PostgreSQL)
├── .github/workflows/ci.yml               # CI: gitleaks, dependency-review, trivy, backend & frontend checks
├── docs/
│   ├── PRODUCT_OVERVIEW.md                # Product scope and SaaS status
│   ├── architecture.md                    # Stack, backend packages, frontend routes, request flow
│   ├── requirements.md                    # Functional & non-functional requirements
│   ├── database.md                        # Schema overview & Flyway migrations V1–V30
│   ├── api.md                             # REST API endpoint reference
│   ├── USER_ROLES_AND_PERMISSIONS.md      # Two-account model & enforcement
│   ├── MULTI_TENANCY.md                   # Tenant isolation across auth, services, storage & DB
│   ├── SECURITY.md                        # Security controls & residual risks
│   ├── production-security.md             # Production hardening & CI release checklist
│   ├── development.md                     # Local setup, testing & troubleshooting
│   ├── DEPLOYMENT.md                      # Build & deployment guide
│   ├── operations-runbook.md              # Backups, restore drills, health & incident response
│   ├── whatsapp-integration.md            # Multi-tenant Meta WhatsApp Cloud API guide
│   ├── ROADMAP.md                         # Current scope & future SaaS priorities
│   ├── Financial-Management-System-Roadmap-Updated.md  # Historical phased build blueprint
│   └── adr/                               # Architecture Decision Records (0001–0007)
├── docker-compose.yml                     # Local PostgreSQL 17 Alpine service
├── .env.example                           # Backend & database environment template
├── .editorconfig
├── .gitattributes
├── .gitignore
└── README.md
```

## Quick start

Prerequisites:

- Git
- Docker Desktop or Docker Engine with Compose v2
- JDK 25 (e.g., Eclipse Temurin 25) with `JAVA_HOME` set — Maven is provided via the wrapper
- Node.js 24 LTS (`.nvmrc`) and npm

1. Copy environment templates:

```bash
cp .env.example .env                              # Windows: Copy-Item .env.example .env
cp frontend/.env.example frontend/.env.local      # Windows: Copy-Item frontend\.env.example frontend\.env.local
```

Review `.env` and replace local development placeholders (`POSTGRES_PASSWORD`, matching `DB_PASSWORD`, and a Base64 32+ byte `APP_AUTH_JWT_SECRET`; see [Development Setup](docs/development.md)). Never put production credentials in `.env`.

2. Start PostgreSQL and wait until healthy:

```bash
docker compose up -d --wait postgres
docker compose ps
```

3. Run the backend:

```powershell
# Windows PowerShell
cd backend
.\mvnw.cmd spring-boot:run
```

```bash
# Linux / macOS
cd backend
./mvnw spring-boot:run
```

4. Run the frontend in a second terminal:

```bash
cd frontend
npm ci
npm run dev
```

### `SYSTEM_ADMINISTRATOR` bootstrap and local seed

- **Local development seed (`V26`):** Flyway migration `V26__Seed_development_system_admin.sql` seeds a development-only `SYSTEM_ADMINISTRATOR` (`dev@financial.com`) for local non-production databases. **Never apply or rely on `V26` in production.**
- **Production safety block:** When `SPRING_PROFILES_ACTIVE=production`, `SystemAdminBootstrapService.verifyProductionSafety()` refuses startup if an active `dev@financial.com` account exists.
- **Bootstrap CLI / env:** To create or update a `SYSTEM_ADMINISTRATOR` interactively without echoing the password (minimum 12 characters):

```powershell
cd backend
.\mvnw.cmd package -DskipTests
java -jar target\backend-0.0.1-SNAPSHOT.jar --spring.main.web-application-type=none --app.bootstrap.system-admin=true
```

```bash
cd backend
./mvnw package -DskipTests
java -jar target/backend-0.0.1-SNAPSHOT.jar --spring.main.web-application-type=none --app.bootstrap.system-admin=true
```

Alternatively, for automated non-interactive provisioning when no `SYSTEM_ADMINISTRATOR` exists, set `APP_BOOTSTRAP_SYSTEM_ADMIN_ENV_ENABLED=true` along with `APP_BOOTSTRAP_SYSTEM_ADMIN_EMAIL`, `APP_BOOTSTRAP_SYSTEM_ADMIN_NAME`, and `APP_BOOTSTRAP_SYSTEM_ADMIN_PASSWORD`.

Once signed in at `/admin/login` (`POST /api/v1/auth/admin/login`), create company accounts in `/admin/companies` (`/api/v1/admin/companies`), which sign in separately at `/login` (`POST /api/v1/auth/company/login`).

### Local URLs

| Service | URL |
| --- | --- |
| Frontend | `http://localhost:3000` |
| Backend health | `http://localhost:8080/api/v1/health` |
| Actuator health | `http://localhost:8080/actuator/health` |
| Swagger UI (non-production) | `http://localhost:8080/swagger-ui.html` |
| OpenAPI JSON (non-production) | `http://localhost:8080/v3/api-docs` |
| API base path | `/api/v1` |

### Build and test

| Component | Command (from the component directory) |
| --- | --- |
| Backend full verify | `./mvnw verify` (Windows: `.\mvnw.cmd verify`) |
| Backend WhatsApp & Sale PDF tests | `.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" surefire:test "-Dtest=br.com.financial.whatsapp.**.*Test,br.com.financial.sale.SaleDocumentPdfServiceTest"` |
| Frontend checks & build | `npm ci && npm run lint && npm run typecheck && npm test && npm run build` |
| Frontend E2E (Playwright) | `npm run test:e2e` |

CI (`.github/workflows/ci.yml`) runs Gitleaks secret scanning, PR dependency review, Trivy image scanning (`postgres:17-alpine`), backend `./mvnw -B -ntp verify`, frontend `lint`/`typecheck`/`test`/`build`, and a PostgreSQL Compose health/timezone check.

## Core financial rules

1. Use `BigDecimal` in Java and `NUMERIC`/`DECIMAL` in PostgreSQL for monetary values. Never use `float` or `double` for money.
2. A sale, an account receivable, and a payment are distinct records.
3. Support partial payments and compute outstanding balances from persisted payment allocations.
4. Execute related financial mutations inside database transactions.
5. Prevent duplicate payment processing with `Idempotency-Key` controls and database constraints.
6. Preserve financial audit history; cancel, reverse, or write off posted records rather than deleting them.
7. Separate cash-basis movement (`paymentDate`) from accrual-basis recognition (`saleDate` / `issueDate`).
8. Never trust frontend calculations as authoritative; recalculate and validate totals on the backend.

## Security and privacy

- Stateless HS256 JWT authentication with session (`sid`) revocation validation on every request (`AuthTokenConfiguration`).
- Argon2id password hashing (`Argon2PasswordEncoder`) and refresh token SHA-256 hashing + rotation.
- Strict tenant isolation via JWT `company_id`, repository scoping, and composite `(company_id, id)` database foreign keys.
- Rate limiting on `/api/v1/auth/**` POST requests and mutating `/api/v1/whatsapp/**` endpoints.
- Private per-company filesystem attachment/media storage (`<APP_ATTACHMENTS_STORAGE_DIR>/<companyId>/`) with MIME, extension, magic-byte, and path-traversal checks.
- HTTPS enforcement (`app.security.require-https=true`), strict HTTPS CORS origins, and HSTS in `production` profile.

## WhatsApp Cloud API integration

The tenant-scoped module (`br.com.financial.whatsapp`) supports per-company Meta Embedded Signup, AES-256-GCM encrypted token storage (`APP_WHATSAPP_TOKEN_ENCRYPTION_KEY`), private media uploads (`application/pdf`, `image/jpeg`, `image/png`), sale receipt PDF delivery (`GET /api/v1/sales/{id}/pdf` via `WhatsAppSalePort`), customer opt-in/opt-out and 24-hour customer service window enforcement, Meta templates, transactional outbox retries with ambiguous-timeout duplicate protection, and raw-body HMAC-SHA256 webhooks (`/api/v1/whatsapp/webhook`). Legacy reminder endpoints (`/api/v1/reminders/**`, `/api/v1/webhooks/whatsapp`) remain available for backward compatibility. See [docs/whatsapp-integration.md](docs/whatsapp-integration.md).

## Documentation

- [Product Overview](docs/PRODUCT_OVERVIEW.md)
- [Architecture](docs/architecture.md)
- [Requirements](docs/requirements.md)
- [Database Design](docs/database.md)
- [API Reference](docs/api.md)
- [User Roles and Permissions](docs/USER_ROLES_AND_PERMISSIONS.md)
- [Multi-Tenancy](docs/MULTI_TENANCY.md)
- [Security Overview](docs/SECURITY.md)
- [Production Security Checklist](docs/production-security.md)
- [Development Setup](docs/development.md)
- [Deployment Guide](docs/DEPLOYMENT.md)
- [Operations Runbook](docs/operations-runbook.md)
- [WhatsApp Integration](docs/whatsapp-integration.md)
- [Roadmap](docs/ROADMAP.md)
- [Historical Phased Construction Roadmap](docs/Financial-Management-System-Roadmap-Updated.md)
- Architecture Decision Records: [ADR 0001](docs/adr/0001-modular-monolith.md), [ADR 0002](docs/adr/0002-postgresql-and-flyway.md), [ADR 0003](docs/adr/0003-payment-and-allocation-model.md), [ADR 0004](docs/adr/0004-inventory-quantity-tracking.md), [ADR 0005](docs/adr/0005-cash-and-accrual-reporting.md), [ADR 0006](docs/adr/0006-product-service-catalog-rules.md), [ADR 0007](docs/adr/0007-two-account-model-and-tenant-isolation.md)

## Definition of done & contributing

A feature is complete only when backend business rules, Flyway migrations, authorization/tenant isolation, validation, error handling, frontend workflows, automated tests, and documentation are updated together.

## License

No license has been selected yet. Add a `LICENSE` file before distributing or accepting external contributions.
