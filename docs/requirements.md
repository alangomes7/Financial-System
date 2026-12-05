# Product Requirements

## 1. Product scope

Build a multi-company financial and commercial management platform with strict tenant isolation. The user interface is in Brazilian Portuguese (`pt-BR`), currency is BRL (`NUMERIC`/`BigDecimal`), date format is `DD/MM/YYYY`, and timezone is `America/Sao_Paulo`.

### In scope

- Multi-company administration (`SYSTEM_ADMINISTRATOR` provisioning & lifecycle).
- Financial overview dashboard (`/`).
- Customer CRM management (`/customers`).
- Simplified product catalog (`/products`, with backend movement and invoice-line endpoints).
- Sales, installment schedules/adjustments, non-fiscal receipt PDFs (`/sales`, `/sales/[id]/documento`).
- Accounts receivable, partial payments, cancellations, and write-offs (`/receivables`).
- Expenses, categories, recurring expenses, attachments, and accounts payable (`/expenses`, `/payables`).
- Cash accounts, payment ledger with idempotency, reversals, refunds, cash-flow reporting, and balance reconciliation (`/payments`).
- Payment reminders and tenant-scoped Meta WhatsApp Cloud API integration (`/reminders`, `/dashboard/settings/integrations/whatsapp`).
- PDF, XLSX, and CSV financial reports (`/reports`).
- Company profile settings (`/settings`), two-account authentication, and audit logging.
- Backend bird registry API (`/api/v1/fiscal/birds`).

### Out of scope / removed from active application

- Commercial SaaS subscription billing, trials, payment gateway billing, and plan entitlements (planned).
- Official CLT payroll compliance (`folha`), eSocial integration, and internal payroll statements (removed).
- Customer negotiations module (removed).
- Standalone supplier management UI/REST CRUD (removed; internal persistence retained for legacy expense/report linkage).
- Electronic tax invoicing (NF-e / NFS-e emission) and statutory tax calculations.
- Bank aggregation/automatic open-finance reconciliation and native mobile applications.

## 2. Roles

Authenticated account types (`AccountType`):

- **`SYSTEM_ADMINISTRATOR`:** Platform operator account managing company provisioning (`CRUD`, activation/deactivation, and credential resets) under `/api/v1/admin/companies/**` (`/admin/companies`). Explicitly prohibited (`403 Forbidden`) from accessing company operational records.
- **`COMPANY`:** Tenant-level login account owning and operating all company business modules (`company`, `customers`, `products`, `sales`, `receivables`, `expenses`, `payables`, `payments`, `notifications`, `reminders`, `whatsapp`, `reports`, and backend `fiscal/birds`). Customers (`customers`) are strictly business records with no login credentials or roles.

Authorization is backend-enforced (HS256 JWT + `sid` session check + `SecurityConfig` + `@PreAuthorize` + `PrincipalResolver`), deriving `companyId` exclusively from the verified `COMPANY` JWT principal.

## 3. Functional requirements

### FR-01 Dashboard

Display current reconciled receivable and payable balances, combined overdue balance (split into receivables and payables), and estimated cash position (`opening balances + all-time net posted cash movement`). Provide a cash-flow period filter (custom range and presets) showing inflows, outflows, net cash movement, and breakdowns by method and cash account.

Dashboard values are computed from persisted backend data (`paymentDate` cash basis for cash flow vs. current snapshots for balances) and never label cash movement as profit.

### FR-02 Customers

Create, view, edit, search, and deactivate customer records using the collaborator profile: full name (`colaborador`), unique validated CPF, RG, contact telephone (`numeroContato`), Google Drive email (`emailGoogleDrive`), CEP, street, address number, optional complement, neighborhood, city, Brazilian UF, optional CTF registration, and optional Criatório UUID association.

Display customer details alongside recent payment reminders. Customers have no login access.

### FR-03 Products

Manage products on `/products` as simplified records with required `name`, available `quantity` (default `0`), and required unit `price` (`V27__Simplify_products.sql`). Sales preserve item names and prices as transaction snapshots and update product quantities on confirmation.

The backend (`ProductController`) also retains `/api/v1/products/{id}/movements` and `/api/v1/products/invoice-lines` batch-import endpoints for inventory movements and source invoice-line metadata.

### FR-04 Sales

Create draft or confirmed sales for an active customer with multiple line items, quantities, unit prices, item discounts, sale discounts, additional charges, and installment schedules. Support inline adjustment of unpaid installment balances (`PUT /api/v1/sales/{id}/installments`), recording payments, confirming drafts, cancelling with reason, viewing/printing the non-fiscal sale document (`/sales/[id]/documento`), and downloading the generated PDF (`GET /api/v1/sales/{id}/pdf`) or sending it directly via WhatsApp.

Sale states include `DRAFT`, `PENDING`, `PARTIALLY_PAID`, `PAID`, `OVERDUE`, and `CANCELLED` (validated by the backend).

### FR-05 Receivables and payments

Create accounts receivable automatically from confirmed sales. Track original amount, due date, outstanding amount, status (`OPEN`, `PARTIALLY_PAID`, `OVERDUE`, `PAID`, `CANCELLED`, `WRITTEN_OFF`), and linked customer.

Record payments independently with amount, payment date, method (`CASH`, `PIX`, `BANK_TRANSFER`, `CREDIT_CARD`, `DEBIT_CARD`, `BOLETO`, `OTHER`), cash account, reference, allocation, and `Idempotency-Key`. Support partial payments, compensating reversals, refunds on posted receipts, and balance reconciliation.

### FR-06 Payables and expenses

Register expense categories, one-time and recurring expenses (`WEEKLY`, `BIWEEKLY`, `MONTHLY`, `QUARTERLY`, `YEARLY`), linked accounts payable, due dates, payment settlements, private per-company file attachments (`PDF`, `PNG`, `JPG`, `WEBP`, `CSV`, `XLSX`), cancellations, and notes. Internal supplier persistence (`SupplierModel`) remains in the backend for historical expense/report compatibility, while standalone supplier CRUD UI/API has been removed.

### FR-07 Cash flow and financial reports

Report actual cash receipts and disbursements (`paymentDate`) filtered by date range, payment method, and cash account (`/api/v1/finance/cash-flow`), and reconcile cash-account balances (`/api/v1/finance/reconciliation`). Distinguish cash movement from accrual recognition.

### FR-08 Negotiations *(Removed / Out of Scope)*

> The customer negotiations workflow (`negotiations`, `negotiation_interactions`, `negotiation_attachments`) has been removed from backend Java code and frontend UI. Historical tables remain in PostgreSQL only as Flyway migration artifacts.

### FR-09 Internal payroll *(Removed / Out of Scope)*

> Internal payroll (`payroll` / `folha`) has been removed from the backend and frontend. Official CLT payroll compliance, eSocial, and statutory tax calculations are out of scope. Historical `payroll_*` tables remain in PostgreSQL only as Flyway migration artifacts.

### FR-10 Notifications and WhatsApp Cloud API

Support two complementary messaging paths using the official Meta WhatsApp Business Platform Cloud API (and optional email config):

1. **Payment reminders (`/reminders`, `/api/v1/reminders`, `/api/v1/notifications`):** Configurable reminder rules (`-3d`, `0d`, `+3d`, `+7d`), manual WhatsApp reminders with attachments (`V28`), delivery attempt history, retries, exclusion of paid/cancelled receivables, and legacy webhook status callbacks (`/api/v1/webhooks/whatsapp`).
2. **Multi-tenant WhatsApp Cloud API (`/dashboard/settings/integrations/whatsapp`, `/api/v1/whatsapp`):** Per-company Meta Embedded Signup, AES-256-GCM encrypted token storage, private media uploads (PDF up to 16 MB, JPG/PNG up to 5 MB), direct sale PDF delivery, customer opt-in/opt-out and 24-hour customer service window enforcement, Meta template sync, transactional outbox retries with ambiguous-timeout duplicate protection, and raw-body HMAC-SHA256 webhooks (`/api/v1/whatsapp/webhook`). See [WhatsApp Integration](whatsapp-integration.md).

### FR-11 Reports and exports

Provide six company-scoped report exports via `GET /api/v1/reports/export` (`/reports`): `RECEIVABLES`, `PAYABLES`, `INCOME_EXPENSE`, `CASH_FLOW`, `SALES`, and `CUSTOMERS_SUPPLIERS`, each exportable in `PDF` (`SimplePdf`), `XLSX` (Apache POI), and `CSV` with optional `from`/`to` date filters.

### FR-12 Audit

Record actor, company, timestamp, `AuditAction`, affected entity, and relevant metadata in `audit_events` for sensitive operations. Never log passwords, JWTs, or Meta access tokens.

## 4. Non-functional requirements

### NFR-01 Usability

Responsive Brazilian Portuguese (`pt-BR`) Next.js interface with accessible dialogs (`ConfirmDialog`), skip-to-content navigation, client/server validation, loading/empty/error states, and toast feedback.

### NFR-02 Data integrity

Transactional service boundaries, PostgreSQL composite tenant foreign keys, `BigDecimal`/`NUMERIC` monetary precision, `Idempotency-Key` duplicate protection on payments and WhatsApp sends, and immutable posted financial history (cancel/reverse/write-off instead of hard delete).

### NFR-03 Security

Stateless HS256 JWT + stateful `sid` session validation, Argon2id password hashing, AES-256-GCM token encryption, HMAC-SHA256 webhook verification, auth & WhatsApp rate limiting, private per-company attachment storage with magic-byte/MIME validation, HTTPS/HSTS in `production`, and startup refusal if dev seed `dev@financial.com` is active in `production`.

### NFR-04 Reliability

PostgreSQL `backup.sh` and `restore-drill.sh` scripts, Actuator liveness/readiness probes, `/api/v1/health`, and retryable transactional outbox dispatch (`FOR UPDATE SKIP LOCKED`) with ambiguous-timeout safeguards.

### NFR-05 Maintainability

Modular Spring Boot packages (`br.com.financial.*`), feature-oriented Next.js App Router pages, Flyway migrations (`V1`–`V30`), SpringDoc OpenAPI, and automated JUnit/Testcontainers, Vitest, and Playwright test suites.

### NFR-06 Localization

Use `pt-BR`, `BRL`, `DD/MM/YYYY`, and `America/Sao_Paulo`. Store timestamps in UTC (`TIMESTAMPTZ`) and render in the configured timezone.

## 5. Domain glossary

- **Sale:** A commercial record of goods or services provided to a customer (`DRAFT`, `PENDING`, `PARTIALLY_PAID`, `PAID`, `OVERDUE`, `CANCELLED`). A sale is not proof that money was received.
- **Receivable:** An amount owed by a customer to the company, created from a confirmed sale, tracking original amount, due date, outstanding balance, and settlement status.
- **Payable:** An obligation owed by the company arising from an expense, with due date and outstanding balance.
- **Expense:** A business cost recorded with category, recognition/issue date, optional recurrence, and attachments.
- **Payment:** A recorded receipt or disbursement allocated to one or more receivables/payables; supports partial payments, reversals, and refunds.
- **Cash movement:** Actual cash inflow or outflow recorded on `paymentDate`. Net cash movement is inflows minus outflows, distinct from accrual operating results or profit.

## 6. Acceptance criteria

A feature is accepted only when: 1. The UI workflow is functional (where UI is in scope). 2. Backend validation, tenant isolation, and authorization are enforced. 3. Data persists cleanly via Flyway migrations. 4. Error and edge cases are handled. 5. Automated tests cover core behavior. 6. Documentation is updated. 7. External integrations are verified in sandbox/test environments without simulated delivery claims.
