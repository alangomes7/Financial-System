# Backend Architecture & Developer Guide

The **Financial System** backend is a modular monolithic REST API built with **Java 25** and **Spring Boot `4.1.3`** ([`backend/pom.xml`](../../backend/pom.xml)). It powers both the multi-tenant SaaS server (PostgreSQL 17) and the standalone desktop application (SQLite).

| Capability | Technology |
| --- | --- |
| Runtime & Build | Java 25, Maven Wrapper (`./mvnw` / `.\mvnw.cmd`) |
| Web & Validation | Spring Web MVC, Jakarta Bean Validation |
| Persistence & Migrations | Spring Data JPA / Hibernate (`open-in-view: false`, `ddl-auto: validate`, `jdbc.time_zone: UTC`), Flyway (`validate-on-migrate: true`) |
| Databases | PostgreSQL 17 (default/server) & SQLite `3.49.1.0` (`desktop` profile) — see [`docs/database/README.md`](../database/README.md) |
| Security | Spring Security, OAuth2 Resource Server (Nimbus HS256 JWT), BCrypt |
| PDF Generation | OpenPDF `2.0.3` (per-company branding & customizable header/footer canvas) |
| API Docs & Health | Springdoc OpenAPI `3.2.0` (`/swagger-ui.html`, `/v3/api-docs`), Spring Boot Actuator (`/actuator/health`, `/actuator/info`) |
| Utilities & Testing | Lombok, JUnit 5, Spring Boot Test starters, PostgreSQL Testcontainers |

---

## 1. Architecture & Package Structure

### 1.1 Request Lifecycle

```mermaid
flowchart LR
    Client["Client / Desktop UI"] --> DesktopFilter["DesktopApiTokenFilter\n(optional desktop mode)"]
    DesktopFilter --> JwtFilter["JwtAuthenticationFilter\n(+ TenantContext)"]
    JwtFilter --> Controllers["Controllers\n(DTO + Bean Validation)"]
    Controllers --> Services["Services\n(@Transactional + TenantAccessGuard)"]
    Services --> Repos["Repositories\n(Spring Data JPA)"]
    Repos --> DB["PostgreSQL 17 / SQLite"]
    Services --> Storage["LocalFileStorageService"]
    Services --> Pdf["OpenPDF Engine"]
```

The application entry point is [`FinancialApplication.java`](../../backend/src/main/java/br/com/financial/FinancialApplication.java), configured with `@SpringBootApplication`, `@ConfigurationPropertiesScan`, and `@EnableScheduling`.

### 1.2 Top-Level Packages (`br.com.financial.*`)

The codebase is organized into **17 top-level packages** under `backend/src/main/java/br/com/financial/`. Domain modules generally follow the subpackage layout `controller/`, `service/`, `repository/`, `entity/`, `dto/`, and `mapper/`.

| Package | Responsibility |
| --- | --- |
| `admin` | Platform administrator entity/repository (`SystemAdmin`) and tenant management API (`AdminCompanyController`) |
| `auth` | Unified & admin login, refresh, logout, current-user profile, and password/credentials updates |
| `common` | Custom exceptions, `GlobalExceptionHandler`, `ApiErrorResponse`, Brazilian formatters, and Bean Validation annotations |
| `company` | Tenant company entity, 1:1 login account (`CompanyAccount`), profile/branding endpoints, and lifecycle activation |
| `config` | Typed `@ConfigurationProperties`, OpenAPI, CORS, scheduling, UTC clock, admin bootstrap, log masking, and SQLite startup/preflight config |
| `customer` | Tenant-scoped customer CRUD (CPF/CNPJ), soft deletion, profile photo upload/serving, and financial history |
| `dashboard` | Financial summaries, overdue installments, monthly reports, and inventory reports |
| `desktop` | Standalone desktop lifecycle (`/status`, `/shutdown`), first-run setup, encrypted/unencrypted backup archives, and restore staging |
| `installment` | Installment listing, upcoming payments view, due-date updates, and derived installment/financial status calculations |
| `inventory` | Stock movement ledger, stock availability validation, and scheduled movement retention cleanup |
| `payment` | Payment CRUD, cancel/refund actions, multi-installment allocation (`PROGRESSIVE` / `REGRESSIVE`), and balance adjustments |
| `pdf` | Company branding theme/renderer and customizable JSON-based PDF header/footer design engine, assets, and preview |
| `product` | Tenant-scoped product catalog CRUD, soft deletion, and live stock quantity management |
| `reservation` | Unified reservation & sale ("Salle") lifecycle, items, installment scheduling/reconfiguration, down payments, status history, and PDF export |
| `security` | `SecurityConfig`, JWT issuing/validation/revocation, `DesktopApiTokenFilter`, `TenantContext`, `TenantAccessGuard`, and password confirmation |
| `settings` | Per-company timezone, logo metadata, and brand hex color configuration |
| `storage` | `FileStorageService`, local disk storage (`LocalFileStorageService`), upload validation, transactional cleanup, and orphan sweep job |

---

## 2. Security, Authentication & Multi-Tenant Isolation

### 2.1 Stateless Filter Chain

Configured in [`SecurityConfig.java`](../../backend/src/main/java/br/com/financial/security/SecurityConfig.java):

- **CSRF** is disabled and session policy is `SessionCreationPolicy.STATELESS`.
- **CORS** is driven by `CorsProperties` (`app.cors.allowed-origins`):
  - Allowed methods: `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`.
  - Allowed headers: `Authorization`, `Content-Type`, `Accept`, `X-Desktop-Token`.
  - Exposed headers: `Content-Disposition`, `Content-Type`.
  - `allowCredentials: true`.
- Custom `RestAuthenticationEntryPoint` and `RestAccessDeniedHandler` serialize `401` and `403` errors consistently as `ApiErrorResponse`.
- **Filter order:** `DesktopApiTokenFilter` → `JwtAuthenticationFilter` → `UsernamePasswordAuthenticationFilter`.

### 2.2 JWT & Session Handling

Implemented in [`JwtTokenService.java`](../../backend/src/main/java/br/com/financial/security/JwtTokenService.java) and `RevokedTokenService`:

- Signed with **HS256** using Base64-encoded `app.auth.jwt-secret` (must decode to at least **32 bytes**).
- Issues two token types:
  - `ACCESS` token (default TTL: `3600` seconds).
  - `REFRESH` token (default TTL: `604800` seconds).
- Claims embedded in every token: `sub` (account UUID), `jti` (unique UUID), `iss` (`app.auth.jwt-issuer`, default `financial-system`), `token_type`, `account_type` (`SYSTEM_ADMIN` \| `COMPANY_ACCOUNT`), `email`, and `company_id` (present for `COMPANY_ACCOUNT` only).
- Logout revokes tokens by `jti` via `RevokedTokenService`. `JwtAuthenticationFilter` bypasses access-token parsing on `POST /api/auth/logout` and `POST /api/admin/auth/logout` so clients can cleanly log out even with an expired token.
- Passwords are hashed with `BCryptPasswordEncoder`; sensitive credential/account actions verify the current password via `PasswordConfirmationService`.

### 2.3 Multi-Tenant Isolation

Implemented in [`JwtAuthenticationFilter.java`](../../backend/src/main/java/br/com/financial/security/JwtAuthenticationFilter.java), [`TenantContext.java`](../../backend/src/main/java/br/com/financial/security/TenantContext.java), and [`TenantAccessGuard.java`](../../backend/src/main/java/br/com/financial/security/TenantAccessGuard.java):

- On every authenticated `COMPANY_ACCOUNT` request, `JwtAuthenticationFilter` reloads the `CompanyAccount` and its `Company` to verify:
  1. `account.isEnabled()` is `true`.
  2. `company.getStatus()` is `ACTIVE`.
  3. `company.getId()` matches the token's `company_id` claim.
- The verified `company_id` is stored in `TenantContext` (`ThreadLocal<UUID>`) for the duration of the request and always cleared in a `finally` block.
- `company_id` is **never** trusted from client request bodies or query parameters; services read it exclusively via `TenantAccessGuard.requireTenantId()` and check ownership via `assertCompanyOwnership(resourceCompanyId)`.

### 2.4 Desktop Local API Token

[`DesktopApiTokenFilter.java`](../../backend/src/main/java/br/com/financial/security/DesktopApiTokenFilter.java) enforces a per-launch local secret when `app.desktop.enabled=true` and `app.desktop.api-token` is configured:

- Every request must include header `X-Desktop-Token`, compared in constant time via `MessageDigest.isEqual`.
- Exempt requests: CORS preflight (`OPTIONS`) and readiness probes (`GET /actuator/health`, `GET /actuator/health/**`).

### 2.5 Sensitive Data Log Masking

[`SensitiveDataMaskingLayout.java`](../../backend/src/main/java/br/com/financial/config/SensitiveDataMaskingLayout.java), wired into [`logback-spring.xml`](../../backend/src/main/resources/logback-spring.xml), redacts sensitive values with `[REDACTED]` before log lines are emitted:

- `Bearer <token>` values and `X-Desktop-Token` headers.
- JSON and key/value fields matching `password`, `currentPassword`, `newPassword`, `confirmPassword`, `passwordHash`, `password_hash`, `accountPassword`, `accessToken`, `refreshToken`, `encryptedAccessToken`, `jwtSecret`, `apiToken`, `appSecret`, and `APP_ADMIN_BOOTSTRAP_PASSWORD`.

---

## 3. REST API Surface & OpenAPI

The API exposes **16 controllers**. Interactive documentation is served by Springdoc OpenAPI ([`OpenApiConfig.java`](../../backend/src/main/java/br/com/financial/config/OpenApiConfig.java)) with a `bearerAuth` JWT scheme at `/swagger-ui.html` and `/v3/api-docs`. Health and metadata endpoints are exposed at `/actuator/health` and `/actuator/info`.

### 3.1 Authentication & Platform Administration

| Controller | Base Path | Endpoints | Access |
| --- | --- | --- | --- |
| `AuthController` | `/api/auth` | `POST /login`, `POST /refresh`, `POST /logout` | `permitAll` |
| | | `GET /me`, `PUT /me/credentials` | `COMPANY_ACCOUNT`, `SYSTEM_ADMIN` |
| | | `POST /change-password` | `COMPANY_ACCOUNT` |
| `AdminAuthController` | `/api/admin/auth` | `POST /login`, `POST /refresh`, `POST /logout` | `permitAll` |
| | | `POST /change-password`, `PUT /credentials` | `SYSTEM_ADMIN` |
| `AdminCompanyController` | `/api/admin/companies` | `POST /`, `GET /`, `GET /{id}`, `PUT /{id}`, `PUT /{id}/credentials`, `POST /{id}/activate`, `POST /{id}/deactivate` | `SYSTEM_ADMIN` |

### 3.2 Company Operations (`ROLE_COMPANY_ACCOUNT`)

| Controller | Base Path | Endpoints |
| --- | --- | --- |
| `CompanyProfileController` | `/api/company` | `GET /me`, `PUT /me`, `PUT /me/credentials`, `POST /me/change-password`, `PUT /me/branding`, `POST/GET/DELETE /me/logo` |
| `CompanySettingsController` | `/api/settings` | `GET /`, `PUT /`, `PUT /branding`, `POST/GET/DELETE /branding/logo` |
| `CompanyPdfSettingsController` | `/api/settings/pdf-design` | `GET /`, `PUT /`, `POST /reset`, `POST /preview`, `GET/POST /assets`, `GET/DELETE /assets/{assetId}` |
| `CustomerController` | `/api/customers` | `POST /`, `GET /`, `GET /{id}`, `GET /{id}/financial-history`, `PUT /{id}`, `POST/GET/DELETE /{id}/photo`, `POST /{id}/deactivate`, `DELETE /{id}` |
| `ProductController` | `/api/products` | `POST /`, `GET /`, `GET /{id}`, `PUT /{id}`, `POST /{id}/deactivate`, `DELETE /{id}` |
| `InventoryController` | `/api/inventory` | `GET /movements`, `POST /movements`, `POST /validate` |
| `ReservationController` | `/api/reservations` | `POST /`, `POST /salles`, `GET /`, `GET /summary`, `GET /payments`, `GET/PUT/DELETE /{id}`, `PATCH /{id}/name`, `PATCH/POST /{id}/status`, `POST /{id}/cancel`, `POST /{id}/installments`, `PUT /{id}/installments/schedule`, `POST /{id}/payments`, `PUT/DELETE /{id}/payments/{paymentId}`, `POST /{id}/payments/{paymentId}/cancel`, `POST /{id}/payments/{paymentId}/refund`, `GET /{id}/pdf` |
| `InstallmentController` | `/api/installments` | `GET /`, `GET /upcoming`, `GET /{id}`, `PUT /{id}/due-date` |
| `PaymentController` | `/api` | `POST /installments/{installmentId}/payments`, `GET /payments`, `GET/PUT/DELETE /payments/{id}`, `POST /payments/{id}/cancel`, `POST /payments/{id}/refund` |
| `DashboardController` | `/api/dashboard` | `GET /financial-summary`, `GET /overdue-installments`, `GET /monthly-report`, `GET /inventory-report` |

### 3.3 Desktop Mode Endpoints

| Controller | Base Path | Endpoints | Access |
| --- | --- | --- | --- |
| `DesktopLifecycleController` | `/api/desktop` | `GET /status`, `POST /shutdown` | `permitAll` *(protected by `X-Desktop-Token` when set)* |
| `DesktopSetupController` | `/api/desktop/setup` | `GET /status`, `POST /initialize` | `permitAll` *(protected by `X-Desktop-Token` when set)* |
| `DesktopBackupController` | `/api/desktop/backups` | `GET /`, `POST /`, `GET /download`, `POST /inspect`, `POST /stage-restore`, `GET/PUT /schedule` | `COMPANY_ACCOUNT` |

---

## 4. Validation & Error Handling

### 4.1 Brazilian Domain Validators

Located under `br.com.financial.common.validation` (with formatting helpers in `BrazilianFormatters`):

- `@ValidCpf` (`CpfValidator`)
- `@ValidCnpj` (`CnpjValidator`)
- `@ValidTaxIdentifier` (`TaxIdentifierValidator` — CPF or CNPJ)
- `@ValidCtfNumber` (`CtfValidator`)
- `@ValidPhone` (`PhoneValidator`)

### 4.2 Standardized Error Responses

[`GlobalExceptionHandler.java`](../../backend/src/main/java/br/com/financial/common/exception/GlobalExceptionHandler.java) converts exceptions into [`ApiErrorResponse`](../../backend/src/main/java/br/com/financial/common/response/ApiErrorResponse.java) (`timestamp`, `status`, `error`, `message`, `path`, and optional `fieldErrors` omitted when empty):

| HTTP Status | Handled Exceptions |
| --- | --- |
| `400 Bad Request` | `MethodArgumentNotValidException`, `ConstraintViolationException`, `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException`, `MultipartException`, `BadRequestException` |
| `401 Unauthorized` | `UnauthorizedException`, invalid/expired/revoked JWT, missing or invalid `X-Desktop-Token` |
| `403 Forbidden` | `AccessDeniedException`, `ForbiddenException`, `TenantContextMissingException` |
| `404 Not Found` | `ResourceNotFoundException`, `NoResourceFoundException` |
| `409 Conflict` | `ConflictException`, `InsufficientStockException`, `DataIntegrityViolationException`, `OptimisticLockingFailureException`, `ObjectOptimisticLockingFailureException` |
| `413 Content Too Large` | `MaxUploadSizeExceededException` |
| `500 Internal Server Error` | Fallback handler for unexpected exceptions (logged without leaking stack traces) |

---

## 5. File Storage, PDF Engine & Scheduled Jobs

### 5.1 Local File Storage (`storage/`)

- `LocalFileStorageService` stores tenant-scoped uploaded files on disk under `app.storage.local-base-dir` (`./data/storage` in server mode; `${user.home}/.financial-system/storage` in desktop mode).
- `FileValidationService` checks MIME types and file size limits configured via [`StorageProperties.java`](../../backend/src/main/java/br/com/financial/storage/StorageProperties.java):
  - Default file max size: `512000` bytes (`500 KB`).
  - Company logo max size: `2097152` bytes (`2 MB`).
  - Spring servlet multipart limits: `12MB` per file, `55MB` per request.
- `TransactionalStorageCleaner` coordinates disk cleanup with database transaction commit/rollback outcomes.

### 5.2 PDF Generation & Design Engine (`pdf/`, `ReservationPdfService`)

Built on **OpenPDF `2.0.3`**, supporting two layers of customization:

- **Company branding:** `PdfBrandingService`, `PdfBrandingTheme`, and `PdfBrandingRenderer` apply each company's uploaded logo and hex brand palette (`brand_primary_color`, `brand_secondary_color`, `brand_accent_color`).
- **Custom header/footer designer:** `PdfDesignDocument`, `PdfDesignValidator`, `PdfDesignRenderer`, `PdfTokenResolver`, and `DefaultPdfDesigns` render tenant-configured JSON canvas layouts with dynamic tokens, live PDF previews (`POST /api/settings/pdf-design/preview`), and tenant-scoped image assets (`company_pdf_assets`).

### 5.3 Scheduled Jobs (`@EnableScheduling`)

| Service | Schedule / Config | Purpose |
| --- | --- | --- |
| `StockMovementRetentionCleanupService` | Daily at `0 30 2 * * *` UTC (`app.inventory.retention.*`) | Purges `stock_movements` older than `6` months (default) **only** for fully paid, non-cancelled reservations |
| `StorageOrphanCleanupService` | Fixed interval `86400000` ms (`24h`), grace period `24h` (`app.storage.orphan-*`) | Removes unreferenced uploaded files from local storage |
| `DesktopBackupScheduleService` | Configurable via `GET/PUT /api/desktop/backups/schedule` | Runs automated desktop backup archives when enabled |

---

## 6. Configuration Profiles & Environment Variables

### 6.1 Spring Profiles

| Profile | File | Key Behavior |
| --- | --- | --- |
| Default | [`application.yml`](../../backend/src/main/resources/application.yml) | PostgreSQL datasource, Flyway PostgreSQL migrations, imports optional `.env` / `../.env` when profile is `!test` |
| `dev` | [`application-dev.yml`](../../backend/src/main/resources/application-dev.yml) | Enables [`AdminBootstrapConfig`](../../backend/src/main/java/br/com/financial/config/AdminBootstrapConfig.java) with local dev credentials (`dev@financial.com` / `DevAdmin123!`) when no `SystemAdmin` exists yet |
| `desktop` | [`application-desktop.yml`](../../backend/src/main/resources/application-desktop.yml) | Binds `127.0.0.1`, graceful shutdown (`15s`), SQLite datasource & migrations, desktop API/backup endpoints, Tauri CORS origins |
| `test` | [`application-test.yml`](../../backend/src/test/resources/application-test.yml) | PostgreSQL Testcontainers settings; disables admin bootstrap, orphan cleanup, and retention cleanup |
| `desktop-test` | [`application-desktop-test.yml`](../../backend/src/test/resources/application-desktop-test.yml) | Overrides for SQLite desktop integration tests (activated with `desktop`) |

### 6.2 Key Environment Variables

| Variable | Default (`application.yml` / `desktop`) | Description |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | HTTP port |
| `DB_URL` | `jdbc:postgresql://localhost:5432/finance_db` | PostgreSQL JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | `finance_user` / `change_me_local_only` | PostgreSQL credentials |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://127.0.0.1:3000` *(adds Tauri origins in `desktop`)* | Comma-separated allowed CORS origins |
| `APP_AUTH_JWT_SECRET` | *(dev placeholder — override in prod!)* | Base64 HS256 signing key (min 32 decoded bytes) |
| `APP_AUTH_JWT_ISSUER` | `financial-system` | Expected JWT `iss` claim |
| `APP_AUTH_ACCESS_TOKEN_EXPIRATION_SECONDS` | `3600` | Access token lifetime |
| `APP_AUTH_REFRESH_TOKEN_EXPIRATION_SECONDS` | `604800` | Refresh token lifetime |
| `APP_ADMIN_BOOTSTRAP_ENABLED` | `false` (`true` in `dev`) | Bootstraps initial `SystemAdmin` if none exist |
| `APP_ADMIN_BOOTSTRAP_NAME` / `_EMAIL` / `_PASSWORD` | `System Administrator` / *(empty)* / *(empty)* | Initial admin details when bootstrap is enabled |
| `APP_STORAGE_PROVIDER` | `local` | Storage backend provider |
| `APP_STORAGE_LOCAL_BASE_DIR` | `./data/storage` (`${user.home}/.financial-system/storage` in `desktop`) | Root directory for uploaded files |
| `APP_STORAGE_MAX_FILE_SIZE_BYTES` | `512000` | Max upload size for standard files |
| `APP_STORAGE_ORPHAN_CLEANUP_ENABLED` | `true` (`false` in tests) | Enables orphan file cleanup job |
| `APP_STORAGE_ORPHAN_CLEANUP_INTERVAL_MS` | `86400000` | Orphan sweep interval in milliseconds |
| `APP_STORAGE_ORPHAN_GRACE_PERIOD_HOURS` | `24` | Minimum age before deleting an unreferenced file |
| `APP_INVENTORY_RETENTION_CLEANUP_ENABLED` | `true` (`false` in tests) | Enables stock movement retention job |
| `APP_INVENTORY_RETENTION_CLEANUP_CRON` | `0 30 2 * * *` | Cron expression (evaluated in UTC) |
| `APP_INVENTORY_RETENTION_PAID_CLEANUP_MONTHS` | `6` | Retention period for movements on paid reservations |
| `APP_INVENTORY_RETENTION_REPORT_MONTHS` | `24` | Reporting lookback window |
| `APP_DESKTOP_DB_PATH` | `${user.home}/.financial-system/database/financial.db` | SQLite database file path (`desktop` profile) |
| `APP_DESKTOP_API_TOKEN` | *(empty)* | Expected `X-Desktop-Token` secret (`desktop` profile) |
| `APP_DESKTOP_BACKUPS_DIR` | `${user.home}/.financial-system/backups` | Directory for desktop ZIP backups |
| `APP_DESKTOP_VERSION` | `0.1.1` | Version recorded in backup manifests |

---

## 7. Local Development, Building & Desktop Packaging

### 7.1 Prerequisites

- **Java 25 JDK** (including `jlink` if building the desktop runtime image).
- **Docker** (for local PostgreSQL and running Testcontainers integration tests).

### 7.2 Running Locally

Ensure `.env` exists (copied from [`.env.example`](../../.env.example)) and start PostgreSQL for server mode:

```powershell
# Start PostgreSQL (from repo root)
docker compose up -d --wait postgres

# Run backend with dev profile (Windows PowerShell)
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"

# Run backend in SQLite desktop mode (no Docker required)
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=desktop"
```

```bash
# Linux / macOS
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

### 7.3 Packaging for Desktop Distribution

Use [`scripts/build-backend.ps1`](../../scripts/build-backend.ps1) (Windows) or [`scripts/build-backend.sh`](../../scripts/build-backend.sh) (Linux/macOS):

1. Runs Maven `package -DskipTests` (skip with `-SkipMavenBuild` on PowerShell).
2. Copies the fat JAR to `desktop/src-tauri/resources/backend/financial-backend.jar`.
3. Optionally writes a gitignored `desktop/src-tauri/resources/bootstrap.env` if `APP_ADMIN_BOOTSTRAP_ENABLED=true` with email and password configured.
4. Builds a trimmed Java 25 runtime image via `jlink` (`--strip-debug --no-man-pages --no-header-files --compress=zip-6`) into `desktop/src-tauri/resources/jre/`.

---

## 8. Testing & CI

The backend test suite contains **55 test classes** under `backend/src/test/java/br/com/financial/`:

- **Unit tests:** Brazilian validators, `AdminBootstrapConfigTest`, `SensitiveDataMaskingLayoutTest`, `JwtTokenServiceTest`, `TenantContextAndGuardTest`, `FinancialStatusServiceTest`, `InstallmentCalculationServiceTest`, `UpcomingPaymentsServiceTest`, `InventoryValidationServiceTest`, `StockMovementRetentionCleanupServiceTest`, `PaymentAllocationCalculatorTest`, `PaymentAllocationServiceTest`, `PaymentSequenceCalculatorTest`, `ReservationCalculationServiceTest`, `ReservationInstallmentReconfigurationServiceTest`, `DownPaymentAndRemainingInstallmentsServiceTest`, `ReservationPdfServiceTest`, PDF branding/design engine tests, and file validation/storage tests.
- **PostgreSQL integration tests:** Extend `AbstractIntegrationTest` (`postgres:17-alpine` via Testcontainers, profile `test`).
- **SQLite desktop integration tests:** Extend `AbstractSqliteIntegrationTest` (temp file DB, profiles `desktop,desktop-test`).

### Commands

```powershell
# Full build and verification (Windows PowerShell)
cd backend
.\mvnw.cmd -B -ntp verify

# Run targeted test classes
.\mvnw.cmd test -Dtest=AuthAndCompanyIntegrationTest,TenantIsolationIntegrationTest,PaymentAllocationIntegrationTest
```

```bash
# Linux / macOS
cd backend && ./mvnw -B -ntp verify
```

### CI Workflows

- [`.github/workflows/backend.yml`](../../.github/workflows/backend.yml): Sets up Java 25, runs `./mvnw -B -ntp verify`, summarizes surefire/failsafe reports with [`scripts/summarize_maven_tests.py`](../../scripts/summarize_maven_tests.py), and uploads test reports on failure.
- [`.github/workflows/desktop-backend.yml`](../../.github/workflows/desktop-backend.yml): Runs SQLite and desktop lifecycle/backup integration tests against Java 25.

---

## Related Files & Documentation

- [Database Architecture & Operations (`docs/database/README.md`)](../database/README.md)
- [Project Overview (`README.md`)](../../README.md)
- [Maven Build (`backend/pom.xml`)](../../backend/pom.xml)
- [Base Config (`backend/src/main/resources/application.yml`)](../../backend/src/main/resources/application.yml)
- [Dev Profile (`backend/src/main/resources/application-dev.yml`)](../../backend/src/main/resources/application-dev.yml)
- [Desktop Profile (`backend/src/main/resources/application-desktop.yml`)](../../backend/src/main/resources/application-desktop.yml)
- [Backend Packaging Scripts (`build-backend.ps1`)](../../scripts/build-backend.ps1) / [(`build-backend.sh`)](../../scripts/build-backend.sh)
- [Backend CI Workflow (`.github/workflows/backend.yml`)](../../.github/workflows/backend.yml)
- [Desktop Backend CI Workflow (`.github/workflows/desktop-backend.yml`)](../../.github/workflows/desktop-backend.yml)
