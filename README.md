# Financial Management System

A modern, secure, multi-company modular monolith for managing Brazilian companies with strict tenant isolation. It centralizes customers (CRM/business records only), suppliers, products and services, sales, income, expenses, accounts payable and receivable, internal payment statements, customer negotiations, payment reminders, and financial reporting.

Each company operates in an isolated tenant workspace via a dedicated `COMPANY` account, while platform operators use a separate `SYSTEM_ADMINISTRATOR` account to create, update, activate/deactivate, and reset credentials for company accounts without access to company operational data.

## Project status

**Stage:** Phase 1 — repository and local development environment\
**Current scope:** Single company, Brazilian Portuguese interface, BRL
currency, internal payslips, email and WhatsApp reminders.

> The frontend and backend are runnable skeletons (health check only).
> Business modules have not been implemented yet; the documents in `docs/`
> define the target requirements.

## Key decisions

  -----------------------------------------------------------------------
  Area                                Decision
  ----------------------------------- -----------------------------------
  Business model                      Single company

  Architecture                        Modular monolith

  Frontend                            Next.js, React, TypeScript

  Backend                             Java 25 (LTS) and Spring Boot 4.1

  Database                            PostgreSQL

  Persistence                         Spring Data JPA / Hibernate

  Migrations                          Flyway

  UI                                  Tailwind CSS and shadcn/ui

  Charts                              Recharts

  Validation                          Zod (frontend), Bean Validation
                                      (backend)

  API                                 Versioned REST API

  API documentation                   Springdoc OpenAPI

  Authentication                      Spring Security and JWT

  Infrastructure                      Docker and Docker Compose

  Notifications                       Email and official WhatsApp
                                      Business Platform Cloud API

  Language                            Brazilian Portuguese (`pt-BR`)

  Currency                            Brazilian Real (`BRL`)

  Date format                         `DD/MM/YYYY`

  Time zone                           `America/Sao_Paulo`
  -----------------------------------------------------------------------

See [Architecture](docs/architecture.md),
[Requirements](docs/requirements.md), [Database
Design](docs/database.md), [API Guidelines](docs/api.md), [Development
Roadmap](docs/roadmap.md), and [Development Setup](docs/development.md).

## Main capabilities

-   **Dashboard:** income, expenses, net result, receivables, payables,
    overdue amounts and financial charts.
-   **Customers (CRM):** customer profiles, contact details, purchase
    and payment history.
-   **Products and services:** catalog, pricing, costs, categories and
    optional inventory tracking.
-   **Sales:** sales with multiple items, discounts, payment terms,
    installments and partial payments.
-   **Financial management:** accounts receivable, accounts payable,
    income, expenses and cash-flow reporting.
-   **Negotiations:** proposals, notes, attachments, follow-ups,
    historical agreements and conversion into sales.
-   **Internal payroll:** employee records and internal payment
    statements (payslips) in PDF.
-   **Notifications:** scheduled and manual payment reminders through
    email and WhatsApp.
-   **Reports:** PDF, XLSX and CSV exports.
-   **Access control:** users, roles, permissions and audit history.

## Repository structure

``` text
financial-management-system/
├── frontend/                  # Next.js application
├── backend/                   # Spring Boot application
├── infrastructure/
│   ├── docker/                # Container-related configuration
│   └── database/              # Database support files (init scripts)
├── .github/workflows/ci.yml   # CI: builds, tests, secret scan
├── docs/
│   ├── architecture.md
│   ├── requirements.md
│   ├── database.md
│   ├── api.md
│   ├── roadmap.md
│   └── development.md
├── docker-compose.yml
├── .env.example
├── .editorconfig
├── .gitattributes
├── .gitignore
└── README.md
```

## Quick start

Prerequisites:

- Git
- Docker Desktop or Docker Engine with Compose v2
- JDK 25 (e.g. Eclipse Temurin 25) with `JAVA_HOME` set — Maven is provided by the wrapper
- Node.js 24 LTS and npm

``` bash
git clone <repository-url>
cd Financial-System
cp .env.example .env                              # Windows: Copy-Item .env.example .env
cp frontend/.env.example frontend/.env.local      # Windows: Copy-Item frontend\.env.example frontend\.env.local
```

Review `.env` and replace the development placeholders (at least
`POSTGRES_PASSWORD`, the matching `DB_PASSWORD`, and
`APP_AUTH_JWT_SECRET`). Generate the JWT key as described in
[Development Setup](docs/development.md). Never use production credentials
in local development.

Start the database and wait until it reports `(healthy)`:

``` bash
docker compose up -d --wait postgres
docker compose ps
```

Run the backend (Windows PowerShell):

``` powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Run the backend (Linux/macOS):

``` bash
cd backend
./mvnw spring-boot:run
```

Run the frontend in a second terminal:

``` bash
cd frontend
npm ci
npm run dev
```

### Initial `SYSTEM_ADMINISTRATOR` bootstrap (no hardcoded credentials)

Hardcoded development credentials (`dev@financial.com`) are removed and blocked in production (`SystemAdminBootstrapService.verifyProductionSafety()`).

To bootstrap or update the initial `SYSTEM_ADMINISTRATOR` account from environment variables (`APP_BOOTSTRAP_SYSTEM_ADMIN_ENV_ENABLED=true`, `APP_BOOTSTRAP_SYSTEM_ADMIN_EMAIL`, `APP_BOOTSTRAP_SYSTEM_ADMIN_NAME`, `APP_BOOTSTRAP_SYSTEM_ADMIN_PASSWORD`) or via an interactive CLI reset:

```powershell
.\mvnw.cmd package -DskipTests
java -jar target\backend-0.0.1-SNAPSHOT.jar --spring.main.web-application-type=none --app.bootstrap.system-admin=true
```

```bash
./mvnw package -DskipTests
java -jar target/backend-0.0.1-SNAPSHOT.jar --spring.main.web-application-type=none --app.bootstrap.system-admin=true
```

The CLI command prompts for email, display name, and a password of at least 12 characters without echoing it, then stores its Argon2id hash in `auth_accounts`. Once logged in at `/admin/login` (or `POST /api/v1/auth/admin/login`), the `SYSTEM_ADMINISTRATOR` provisions company accounts under `/admin/companies` (`/api/v1/admin/companies`), which log in separately at `/login` (`POST /api/v1/auth/company/login`).
passwords as command-line arguments or commit them to files. This account is
for development only and must not be used in production.

Local URLs:

| Service          | URL                                      |
| ---------------- | ---------------------------------------- |
| Frontend         | http://localhost:3000                    |
| Backend health   | http://localhost:8080/api/v1/health      |
| Actuator health  | http://localhost:8080/actuator/health    |
| API base path    | `/api/v1`                                |

Swagger UI (Springdoc) and Flyway migrations are introduced in Phase 2.

### Build and test

| Component | Command (from the component directory)                                   |
| --------- | ------------------------------------------------------------------------ |
| Backend   | `./mvnw verify` (Windows: `.\mvnw.cmd verify`)                           |
| Frontend  | `npm ci && npm run lint && npm run typecheck && npm test && npm run build` |

CI (`.github/workflows/ci.yml`) runs the same commands on every push and
pull request, plus a PostgreSQL Compose health check and a gitleaks secret
scan. See [Development Setup](docs/development.md) for details and
troubleshooting.

## Core financial rules

1.  Use `BigDecimal` in Java and `NUMERIC`/`DECIMAL` in PostgreSQL for
    monetary values. Never use `float` or `double` for money.
2.  A sale, an account receivable and a payment are distinct records.
3.  Support partial payments and calculate outstanding balances from
    persisted payment allocations.
4.  Use database transactions for operations that update related
    financial records.
5.  Prevent duplicate payment processing with idempotency controls and
    appropriate database constraints.
6.  Preserve the audit history of financial operations. Cancel or
    reverse posted transactions rather than physically deleting them.
7.  Distinguish cash-basis reports (actual receipts and disbursements)
    from accrual-basis reports (recognized income and expenses).
8.  Do not trust frontend totals or calculations as authoritative.
    Recalculate and validate financial operations on the backend.

## Security and privacy

-   Enforce authentication and role-based authorization on the backend.
-   Hash passwords using a modern password-hashing algorithm such as
    BCrypt or Argon2.
-   Protect refresh tokens and implement rotation and revocation.
-   Validate and authorize file uploads.
-   Keep secrets out of source control; use environment variables or a
    secret manager.
-   Use HTTPS in deployed environments.
-   Apply rate limiting and secure error handling.
-   Maintain audit logs for sensitive operations.
-   Design personal-data processing around applicable Brazilian LGPD
    requirements.

## Payroll scope and legal boundary

The initial payroll module creates **internal employee payment
statements**. It is not an official Brazilian payroll, eSocial, tax
calculation or CLT compliance engine. Statutory calculations such as
INSS, IRRF and FGTS must not be represented as legally compliant unless
implemented from validated, current rules and reviewed by qualified
specialists.

## Notifications and external services

Email and WhatsApp integrations must be isolated behind provider
interfaces so providers can be changed without rewriting finance logic.

WhatsApp integration must use the official WhatsApp Business Platform
and follow its template, opt-in, messaging-window and policy
requirements. External providers may charge fees. Do not use unofficial
WhatsApp automation libraries.

Reminder processing should run asynchronously, record delivery attempts
and provider identifiers, retry transient failures with limits and
backoff, and avoid sending reminders for paid or cancelled receivables.

## Development approach

Build and verify the system incrementally:

1.  Foundation, database, authentication and company settings.
2.  Customers, products, inventory and sales.
3.  Financial management and dashboard.
4.  Negotiation history and follow-ups.
5.  Email and WhatsApp reminders.
6.  Internal payroll and PDF payslips.
7.  Reports and exports.
8.  Security review, testing, backups and deployment.

See [Roadmap](docs/roadmap.md) for phase deliverables and acceptance
criteria.

## Definition of done

A feature is complete only when its UI, backend behavior, persistence,
validation, authorization, error handling and automated tests are
implemented. External integrations must be verified against a real
sandbox or test environment. Mock behavior must be clearly identified
and must never be presented as a completed integration.

## Contributing

Before implementing a feature: 1. Read the relevant documentation under
`docs/`. 2. Confirm its data model and API contract. 3. Add or update
Flyway migrations. 4. Implement backend business rules and
authorization. 5. Implement frontend workflows and validation. 6. Add
automated tests. 7. Update the documentation.

Keep pull requests focused and document architectural decisions that
affect data integrity, security or future compatibility.

## License

No license has been selected yet. Add a `LICENSE` file before
distributing or accepting external contributions. Do not assume that
this project is open source until a license is explicitly chosen.
