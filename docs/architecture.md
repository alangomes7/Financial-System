# Technical Architecture

## Stack

| Layer | Implementation |
|---|---|
| Frontend | Next.js `16.4.3` (App Router, `cacheComponents: true`, `partialPrefetching: true`), React `19.3.0`, TypeScript `5`, Tailwind CSS `4`, `react-toastify`, native `fetch`, custom `validation.ts`, Node.js `24` LTS |
| Backend | Java `25`, Spring Boot `4.1.2`, Spring MVC, Spring Security + OAuth2 Resource Server (HS256 JWT + Argon2id), Spring Data JPA, `@EnableScheduling`, `@EnableAsync` |
| Exports & PDFs | Apache POI `5.4.1` (XLSX), CSV, and in-house `SimplePdf` (reports & non-fiscal sale receipts) |
| Database | PostgreSQL `17-alpine`, Flyway (`V1`–`V30`), Hibernate validation (`ddl-auto: validate`) |
| API documentation | SpringDoc OpenAPI `3.2.0` / Swagger UI (disabled in `production` profile) |
| Observability | Spring Boot Actuator (`/actuator/health`, `/actuator/info`) and structured ECS console logging |
| External messaging | Multi-tenant Meta WhatsApp Cloud API (`v24.0`, Embedded Signup, AES-256-GCM tokens) + legacy reminder Cloud API (`v21.0`) |
| Tests & quality | JUnit/Spring tests, Testcontainers PostgreSQL, Vitest `5.0.5`, Playwright `1.65.1`, Spotify `fmt-maven-plugin` |

## Backend structure

`backend/src/main/java/br/com/financial` is a modular monolith containing 14 top-level packages:

- `auth`: Two-account model (`SYSTEM_ADMINISTRATOR`, `COMPANY`), JWT/refresh-token auth, Argon2id hashing, `AuthRateLimitInterceptor`, `PrincipalResolver`, and `SystemAdminBootstrapService` / `SystemAdminBootstrapRunner`.
- `company`: `AdminCompanyController`, `CompanyController`, `CompanyService`, and `CompanyDefaultsInitializer` (seeds 8 expense categories, 3 cash accounts, and 4 reminder rules on company creation).
- `customer`: Customer CRM CRUD (`colaborador`, CPF validation via `@ValidCpf`).
- `product`: Simplified product catalog (`name`, `quantity`, `price`, `active` per `V27`), plus backend `inventory_movements` and `invoice_line_items` batch-import endpoints.
- `sale`: Sales lifecycle (draft/confirm/cancel), items, installment schedules, `PUT /api/v1/sales/{id}/installments` balance adjustment, `GET /api/v1/sales/{id}/pdf` (`SaleDocumentPdfService`), `SaleWhatsAppPortAdapter`, accounts receivable, payments, and write-offs.
- `expense`: Expense categories, one-off and recurring expenses, accounts payable, and `LocalFileAttachmentStorage`.
- `payment`: Cash accounts, payment ledger with `Idempotency-Key`, reversals, refunds, cash-flow summaries, and balance reconciliation.
- `notification`: Reminder rules, customer notification preferences, scheduled/manual reminder queue, WhatsApp reminder attachments, and legacy webhook (`/api/v1/webhooks/whatsapp`).
- `whatsapp`: Multi-tenant Meta WhatsApp Cloud API (`v24.0`) organized into 9 subpackages (`client`, `config`, `controller`, `dto`, `entity`, `repository`, `security`, `service`, `webhook`), decoupled from sales via `WhatsAppSalePort`.
- `fiscal`: Bird registry CRUD only (`BirdController`, `BirdService`, `/api/v1/fiscal/birds`); `fiscal_issuer_settings` is not exposed by application code.
- `report`: CSV, Apache POI XLSX, and `SimplePdf` exports (`ReportController`, `ReportService`).
- `audit`: `AuditService`, `AuditAction`, and `AuditEventModel`.
- `supplier`: Internal persistence only (`SupplierModel`, `SupplierRepository`) retained for legacy expense and report queries; no `SupplierController` or `SupplierService` exists.
- `shared`: `SecurityConfig`, `WebConfig`, `AuthTokenConfiguration`, `PasswordEncoderConfiguration`, `DatabasePasswordConfiguration`, `OpenApiConfig`, `GlobalExceptionHandler` (`ApiErrorResponse`), `HealthController`, `PageResponse`, and tax-document validators.

The `payroll` and `negotiation` modules have been removed from application code (their tables remain in PostgreSQL only as historical Flyway artifacts).

## Frontend structure

`frontend/src/app` uses the Next.js App Router with 16 pages and 1 root layout (`lang="pt-BR"`):

- **Public auth:** `/login`, `/admin/login`.
- **System Administrator (`/admin/companies`):** Company provisioning, editing, activation/deactivation, and password reset.
- **Company (`COMPANY`) workspace:** `/` (main financial overview dashboard — no `/dashboard/page.tsx` exists), `/customers`, `/products` (simplified 3-field CRUD), `/sales`, `/sales/[id]/documento` (printable receipt, backend PDF download, WhatsApp send), `/receivables`, `/reminders`, `/expenses`, `/payables`, `/payments`, `/reports`, `/settings`, and `/dashboard/settings/integrations/whatsapp` (Meta Embedded Signup, templates, history, and message dialog).

Pages for `/suppliers`, `/negotiations`, and `/payroll` have been removed. `frontend/src/components` contains `Providers`, `AppNavigation`, `UserNav`, `ProtectedRoute`, `LoginForm`, `ConfirmDialog`, shared form controls, and WhatsApp integration/reminder components (`components/whatsapp/*`, `whatsapp-reminder-modal.tsx`). `frontend/src/lib` contains native `fetch` API clients, single-flight token refresh (`api.ts`), session context (`auth-context.tsx`), `permissions.ts`, `validation.ts`, `dashboard.ts`, and Vitest unit tests.

## Request flow

```mermaid
sequenceDiagram
  participant U as Browser
  participant F as Next.js
  participant A as Spring API
  participant S as Service
  participant P as PostgreSQL
  participant FS as Private Storage
  participant M as Meta Graph API
  U->>F: Navigate / login / action
  F->>A: REST request + Bearer JWT
  A->>A: HS256 JWT + sid session & role check
  A->>S: Resolve principal (companyId / accountId)
  S->>P: Company-scoped JPA/SQL query
  P-->>S: Entity/DTO or outbox state
  S->>FS: Optional per-company attachment/media I/O
  S-->>A: Response or ApiErrorResponse
  A-->>F: JSON / PDF / XLSX / CSV / media stream
  S-->>M: Async outbox send / Meta webhook sync
```

Configuration is environment-driven through `.env`, `application.yml`, and `application-production.yml`. Docker Compose provisions PostgreSQL (`postgres:17-alpine`) only; no application container definition is present in the root compose file.
