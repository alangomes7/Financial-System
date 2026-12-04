# Architecture

## 1. Architectural approach

Use a **modular monolith**: one deployable Spring Boot backend
containing clearly separated business modules, plus a separate Next.js
frontend. This keeps deployment and transactional boundaries simple while
enforcing multi-company tenant isolation in every layer.

Modules should communicate through explicit service interfaces and
domain-level operations. Avoid direct access to another module's
repositories where a service API is appropriate.

The architecture decisions are recorded in [the ADR set](./adr/):
[0001: modular monolith](./adr/0001-modular-monolith.md),
[0002: PostgreSQL and Flyway](./adr/0002-postgresql-and-flyway.md),
[0003: payment and allocation model](./adr/0003-payment-and-allocation-model.md),
[0004: inventory quantity tracking](./adr/0004-inventory-quantity-tracking.md),
and [0005: cash and accrual reporting](./adr/0005-cash-and-accrual-reporting.md).

## 2. System context

The diagram shows the MVP system boundary and its external actors and
services. Users access the application through a browser; the backend
owns authorization and business rules. Email and WhatsApp are outbound
providers, while PostgreSQL and file storage are infrastructure
dependencies.

```mermaid
flowchart LR
    SysAdmin[System Administrator]
    Company[Company Account]
    Browser[Web browser]
    System[Financial Management System]
    DB[(PostgreSQL)]
    Files[(File storage)]
    Email[Email provider]
    WhatsApp[WhatsApp Business Cloud API]

    Admin --> Browser
    Finance --> Browser
    Sales --> Browser
    Employee --> Browser
    Browser <-->|HTTPS / JSON| System
    System <-->|Read and write business data| DB
    System <-->|Store and retrieve attachments and generated documents| Files
    System -->|Payment reminders| Email
    System -->|Payment reminders| WhatsApp
```

## 3. Logical architecture

``` text
Browser / Mobile browser
          |
          v
Next.js frontend (TypeScript)
          |
          | HTTPS / JSON REST
          v
Spring Boot application
  ├── Authentication and authorization
  ├── Company settings
  ├── Customers and CRM
  ├── Products and inventory
  ├── Sales and payments
  ├── Finance (receivables, payables, expenses)
  ├── Negotiations
  ├── Payroll (internal statements)
  ├── Notifications
  ├── Reports
  └── Audit
          |
          v
PostgreSQL database
          |
          +---- File storage abstraction
          |
          +---- Background job / notification processing
                         |
                         +---- Email provider
                         +---- WhatsApp Business Cloud API
```

## 4. Technology choices

### Frontend

-   Next.js and React with TypeScript.
-   Tailwind CSS and shadcn/ui.
-   React Hook Form and Zod for form state and client-side validation.
-   Recharts for charts.
-   A centralized typed API client; do not scatter raw `fetch` calls
    throughout UI components.

### Backend

-   Java 25 (LTS) for the backend runtime and build.
-   Spring Boot.
-   Spring Security.
-   Spring Data JPA and Hibernate.
-   Bean Validation.
-   Springdoc OpenAPI.
-   BigDecimal for all monetary calculations.

### Persistence

-   PostgreSQL as the authoritative transactional database.
-   Flyway for version-controlled schema migrations.
-   NUMERIC/DECIMAL columns for monetary values.
-   Foreign keys, unique constraints, indexes and transactions for
    integrity.

### Infrastructure

-   Docker and Docker Compose for local development.
-   GitHub Actions for build and test automation.
-   Environment-based configuration.
-   Automated database backups and a tested restore procedure before
    production use.

Pin compatible dependency versions when initializing the repository; do
not assume that every library's latest release is mutually compatible.

## 5. Two-account & multi-company tenant model

The platform supports exactly two authenticated account types (`auth_accounts`):
- `SYSTEM_ADMINISTRATOR` (`company_id IS NULL`): platform administration (`/api/v1/admin/companies/**`, `/admin/companies`). Explicitly denied (`403`) from all company operational modules.
- `COMPANY` (`company_id IS NOT NULL`, 1:1 with `companies`): single operational login per company tenant (`/api/v1/company/**` and all operational modules).

Customers and negotiation responsible persons (`responsible_name`) are business records owned by a `COMPANY`, never authenticated principals. Every operational table, composite foreign key, disk attachment directory (`<root>/<companyId>/`), native SQL report, and reminder job enforces `company_id` isolation derived strictly from the verified JWT. See [ADR 0007](./adr/0007-two-account-model-and-tenant-isolation.md).

Do not implement tenant routing, tenant resolution or cross-tenant
isolation in the MVP. Do not expose a user-selectable company identifier
as an authorization mechanism.

If multi-tenancy is added later, it requires a separate security and
data-isolation design review. Adding a `company_id` column alone does
not make an application safely multi-tenant.

## 6. Backend module boundaries

Suggested packages, aligned with the existing `br.com.financial`
root package and the feature-oriented packages already used for
`auth`, `user`, and `account`:

``` text
br.com.financial
├── auth
├── user
├── company
├── customer
├── supplier
├── product
├── inventory
├── sale
├── receivable
├── payable
├── expense
├── payment
├── account                 # existing foundation; map to a domain owner before expansion
├── transaction             # existing foundation; map to a domain owner before expansion
├── shared                  # configuration, exceptions, health, pagination
├── payroll
├── negotiation
├── notification
├── report
└── audit
```

Keep each business feature as a package under `br.com.financial`.
Place its controllers, services, repositories, persistence models,
request/response types, mappers, and validation alongside one another;
introduce subpackages only when a feature's size warrants them. Services
own business rules and transaction boundaries. A module must not access
another module's repositories directly; use an explicit service
operation instead.

Controllers must not contain business logic. Do not return JPA entities
directly from public APIs.

The `account` and `transaction` packages are present in the current
foundation. Their ownership and relationship to the planned finance
modules must be resolved before extending them; do not silently create
duplicate account or transaction concepts.

## 7. Frontend module boundaries

``` text
frontend/
└── src/
    ├── app/
    ├── components/
    ├── features/
    │   ├── dashboard/
    │   ├── customers/
    │   ├── products/
    │   ├── sales/
    │   ├── finance/
    │   ├── payroll/
    │   ├── negotiations/
    │   ├── notifications/
    │   ├── reports/
    │   └── settings/
    ├── hooks/
    ├── lib/
    ├── services/
    ├── schemas/
    └── types/
```

Keep presentation components reusable and feature-specific logic within
its feature. Enforce authorization on the backend even when the frontend
hides unavailable navigation items.

## 8. Financial transaction boundaries

Financial operations must be atomic. For example, converting a sale into
receivables should either create all required records or create none.

Use database transactions for: - Creating a sale and its line items. -
Creating receivables from sale payment terms. - Registering a payment
and allocating it to one or more receivables. - Cancelling or reversing
financial records. - Converting an approved negotiation into a sale.

Use idempotency keys or equivalent duplicate-operation protection for
payment registration and external callbacks.

Never derive the authoritative balance from a client-submitted total.
Recalculate on the backend using persisted records.

## 9. Background processing

Notifications and scheduled work must not block HTTP requests.

Use a persistent job/queue approach appropriate to the deployment. For a
small initial installation, a database-backed outbox and scheduled
worker can be sufficient. If a broker is introduced later, keep the
notification service behind an abstraction.

Requirements: - Persist jobs before processing. - Track attempts and
next-attempt time. - Use bounded retries with exponential backoff. -
Make handlers idempotent. - Record provider message IDs and delivery
outcomes. - Provide a way to inspect and retry failed jobs safely.

## 10. File and document storage

Use a storage abstraction for negotiation attachments, receipts and
generated PDFs. Local filesystem storage may be used for development;
production should use durable storage with backups and access controls.

Store metadata in PostgreSQL: - Original filename. - Generated storage
key. - MIME type. - Size. - Uploading user. - Related business record. -
Creation timestamp.

Validate file type and size, generate storage names server-side, and do
not trust client-provided paths.

## 11. Security architecture

-   Spring Security must protect every non-public endpoint.
-   Use password hashing (BCrypt or Argon2).
-   Keep access tokens short-lived.
-   Rotate and revoke refresh tokens.
-   Prefer secure, HttpOnly, SameSite cookies for browser token handling
    where the deployment architecture supports them.
-   Apply CSRF protections when cookie-based authentication is used.
-   Restrict CORS to known frontend origins.
-   Rate-limit login, password recovery and sensitive endpoints.
-   Validate authorization at the service/resource level.
-   Keep secrets out of Git and logs.
-   Audit sensitive financial and administrative operations.

## 12. Future SaaS billing & optional expansion

Core multi-company tenant isolation, separate `SYSTEM_ADMINISTRATOR` and `COMPANY` accounts, tenant-scoped constraints/indexes, per-company storage partitioning, and cross-tenant integration tests are already built into the platform MVP. Deferred items (plan management, SaaS subscription billing, employee sub-accounts, and microservices decomposition) remain out of MVP scope until business requirements justify them.
