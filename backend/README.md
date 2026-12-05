# Backend — Spring Boot

Java 25 (LTS) · Spring Boot 4.1.2 · Maven Wrapper (`3.10.0`) · PostgreSQL 17 · Flyway (`V1`–`V30`).

## Requirements

- JDK 25 (e.g., Eclipse Temurin 25) with `JAVA_HOME` set
- Docker, for local PostgreSQL and Testcontainers integration tests
- Maven is **not** required: use `./mvnw` (Linux/macOS) or `.\mvnw.cmd` (Windows)

## Configuration

Settings live in `src/main/resources/application.yml` (and `application-production.yml` when `SPRING_PROFILES_ACTIVE=production`) and are supplied through environment variables. For local development, the backend automatically imports the repository root `.env` file (`KEY=value` lines; do not quote values). Real environment variables take precedence.

### Core environment variables

| Variable | Default | Notes |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/financial_db` | Set to `jdbc:postgresql://localhost:5432/finance_db` in `.env.example` |
| `DB_USERNAME` | `finance_user` | Database user |
| `DB_PASSWORD` | — (required) | Startup fails if blank (`DatabasePasswordConfiguration`) |
| `SERVER_PORT` | `8080` | HTTP server port |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://127.0.0.1:3000` | Comma-separated origins (HTTPS required in `production`) |
| `APP_AUTH_JWT_SECRET` | — (required) | Base64-encoded random secret of at least 32 bytes (HS256) |
| `APP_AUTH_JWT_ISSUER` | `financial-system` | JWT `iss` claim |
| `APP_AUTH_ACCESS_TOKEN_TTL` | `PT15M` | ISO-8601 duration |
| `APP_AUTH_REFRESH_TOKEN_TTL` | `P30D` | ISO-8601 duration |
| `APP_AUTH_RATE_LIMIT_REQUESTS_PER_MINUTE` | `10` | Per source IP and `POST /api/v1/auth/**` endpoint |
| `APP_ATTACHMENTS_STORAGE_DIR` | `./storage/attachments` | Private per-company directory (`<dir>/<companyId>/`) for expense, reminder, and WhatsApp media |
| `APP_ATTACHMENTS_MAX_SIZE_BYTES` | `5242880` | Max expense/reminder attachment size (5 MB); multipart limit is `16MB` file / `25MB` request |
| `APP_BOOTSTRAP_SYSTEM_ADMIN_ENV_ENABLED` | `false` | Optional one-time env bootstrap for `SYSTEM_ADMINISTRATOR` |
| `APP_NOTIFICATIONS_PROCESSING_ENABLED` | `false` | Enables scheduled `ReminderService.processQueue()` polling |
| `WHATSAPP_*` | `https://graph.facebook.com/v21.0` | Legacy reminder WhatsApp configuration (`notification.WhatsAppProperties`) |
| `APP_WHATSAPP_*` | `https://graph.facebook.com/v24.0` | Multi-tenant WhatsApp Cloud API module; see [WhatsApp Integration](../docs/whatsapp-integration.md) |

## Commands

Run from `backend/` (use `.\mvnw.cmd` on Windows):

| Command | Description |
| --- | --- |
| `./mvnw spring-boot:run` | Run against Compose PostgreSQL (also runs Spotify `fmt-maven-plugin` formatting) |
| `./mvnw test` | Unit + integration tests |
| `./mvnw verify` | Full verification and build `target/backend-*.jar` |
| `java -jar target/backend-0.0.1-SNAPSHOT.jar` | Run the packaged JAR |
| `java -jar target/backend-0.0.1-SNAPSHOT.jar --spring.main.web-application-type=none --app.bootstrap.system-admin=true` | Interactive CLI prompt to bootstrap/reset a `SYSTEM_ADMINISTRATOR` account |

Integration tests (`BackendApplicationTests`, `TenantIsolationIntegrationTest`) start a throwaway `postgres:17-alpine` container via Testcontainers (`TestcontainersConfiguration`). They require Docker; CI always runs them.

## API overview

All business endpoints live under `/api/v1` (plus `/api/whatsapp` alias for the multi-tenant WhatsApp module). See [API Reference](../docs/api.md) for the full endpoint catalog.

- **Public:** `GET /api/v1/health`, `POST /api/v1/auth/company/login`, `POST /api/v1/auth/admin/login`, `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`, `/api/v1/webhooks/whatsapp`, `/api/v1/whatsapp/webhook` (and `/api/whatsapp/webhook`), `/actuator/health{,/liveness,/readiness}`, `/actuator/info`, and OpenAPI (`/v3/api-docs`, `/swagger-ui.html`, disabled in `production`).
- **System Administrator (`ROLE_SYSTEM_ADMINISTRATOR`):** `/api/v1/admin/companies` (list, create, update, activate, deactivate, reset password).
- **Company (`ROLE_COMPANY`):** `/api/v1/company`, `/api/v1/customers`, `/api/v1/products` (including movements & invoice lines), `/api/v1/fiscal/birds`, `/api/v1/sales` (including installment adjustment & `GET /api/v1/sales/{id}/pdf`), `/api/v1/finance/{receivables,expense-categories,expenses,payables,cash-accounts,payments,cash-flow,reconciliation}`, `/api/v1/notifications`, `/api/v1/reminders`, `/api/v1/whatsapp` (and `/api/whatsapp`), and `/api/v1/reports/export`.

Rate limiting is enforced on `POST /api/v1/auth/**` (10 req/min per `remoteAddr:URI` by default) and mutating `/api/v1/whatsapp/**` routes (60 req/min per `company:<companyId>` by default). Behind a proxy, configure `server.forward-headers-strategy: framework` (enabled in `production` profile) so the servlet remote address resolves properly.

## Package layout

`BackendApplication` enables `@EnableScheduling` and `@EnableAsync` (`whatsappTaskExecutor`). Under `br.com.financial`:

```text
br.com.financial
├── BackendApplication.java
├── audit/          # AuditAction, AuditEventModel, AuditService
├── auth/           # AccountType (SYSTEM_ADMINISTRATOR, COMPANY), JWT/Argon2 auth, refresh tokens, rate limit, admin bootstrap
├── company/        # AdminCompanyController, CompanyController, CompanyDefaultsInitializer
├── customer/       # Customer CRM CRUD & CPF validation
├── expense/        # Expense categories, recurring expenses, payables & LocalFileAttachmentStorage
├── fiscal/         # BirdController & BirdService (/api/v1/fiscal/birds; birds only)
├── notification/   # Reminder rules, preferences, scheduled/manual reminders, attachments & legacy WhatsApp webhook
├── payment/        # Cash accounts, payment ledger, reversals, refunds, cash flow & reconciliation
├── product/        # Simplified Product CRUD (V27), inventory movements & invoice-line batch imports
├── report/         # ReportController, ReportService (CSV, Apache POI XLSX, SimplePdf)
├── sale/           # Sales, items, installment adjustments, receivables, write-offs, SaleDocumentPdfService, SaleWhatsAppPortAdapter
├── shared/         # SecurityConfig, WebConfig, AuthTokenConfiguration, GlobalExceptionHandler, HealthController, PageResponse
├── supplier/       # Internal SupplierModel & SupplierRepository only (used by expenses & reports; no REST API)
└── whatsapp/       # Multi-tenant Meta Cloud API v24.0 (client, config, controller, dto, entity, repository, security, service, webhook)
```

`payroll` and `negotiation` packages have been removed from the backend; see [Architecture](../docs/architecture.md) and [Development Setup](../docs/development.md) for details.
