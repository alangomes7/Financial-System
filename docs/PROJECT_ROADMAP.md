# Financial Management System --- Project Construction Roadmap

> **Purpose:** provide an incremental, testable construction plan for
> the financial management system.\
> **Initial deployment model:** one company.\
> **Future direction:** keep the architecture extensible for
> multi-tenant SaaS, without implementing multi-tenancy in the MVP.\
> **Primary stack:** Next.js + TypeScript, Java + Spring Boot,
> PostgreSQL, Flyway, Docker Compose.

---

## 1. Project goals and delivery principles

Build a secure, maintainable financial management application for a
single company, with a clear path to future expansion.

### Core product capabilities

- User authentication, roles, and permissions.
- Customer and supplier management.
- Product and service catalog.
- Sales and receivables.
- Expenses, payables, and payments, including partial payments.
- Cash-flow overview and financial dashboard.
- Negotiation and collection history.
- Email and WhatsApp payment reminders.
- Internal payroll/payment statements.
- Reports and exports (PDF, XLSX, CSV).
- Audit trail and operational safeguards.

### Engineering principles

1.  Deliver in small, working increments.
2.  Design the data model and financial rules before building dependent
    screens.
3.  Keep financial calculations on the backend.
4.  Use `BigDecimal` in Java and `NUMERIC/DECIMAL` in PostgreSQL for
    monetary values.
5.  Use database transactions for operations that change multiple
    financial records.
6.  Preserve financial history: reverse or cancel records instead of
    silently deleting them.
7.  Make APIs explicit, validated, documented, and versionable.
8.  Automate tests, migrations, formatting, and builds.
9.  Do not implement legal payroll calculations or statutory reporting
    without validated requirements and specialist review.

---

## 2. High-level construction sequence

---

Phase Focus Main deliverable Exit condition

---

0 Requirements and Approved scope and Open questions
decisions architecture and assumptions
documented

1 Repository and Running frontend, A developer can
development backend, and start the full
environment PostgreSQL stack locally

2 Backend Spring Boot Health checks,
foundation baseline and migrations,
database migrations validation, and
API docs work

3 Authentication Secure login and Protected
and access role-based access endpoints enforce
control permissions

4 Core master data Customers, CRUD flows work
suppliers, with validation
products, services and tests

5 Sales and Sales, A sale can create
receivables invoices/charges, and track an
receivables amount due

6 Payables and Expenses, payable Expenses and
expenses items, payments payment status
are traceable

7 Financial Partial payments, Balances and
operations reversals, cash cash-flow
flow calculations
reconcile

8 Frontend Dashboard and Main user
application operational screens journeys work end
to end

9 Negotiations and Follow-up history Reminders are
reminders and notifications safe, traceable,
and configurable

10 Payroll Internal statements Outputs are
statements and and exports tested and
reports clearly scoped

11 Hardening and Production-ready Security, backup,
release MVP monitoring, and
deployment checks
pass

---

The sequence is a dependency guide, not a requirement to postpone all
frontend work. Build a minimal frontend shell early, then implement each
business workflow as a vertical slice across frontend, API, and
database.

---

## 3. Detailed phase plan

## Phase 0 --- Requirements, domain rules, and architecture

### Tasks

- [x] Review `README.md` and all documents in `docs/`.
- [x] Confirm the MVP scope and explicitly defer non-MVP features.
- [ ] Define user roles and permissions.
- [x] Define the company's financial calendar and timezone
      (`America/Sao_Paulo`).
- [x] Confirm currency (`BRL`) and display conventions.
- [x] Define the meaning of sale, receivable, payable, expense,
      payment, and cash movement.
- [x] Decide whether the first release needs inventory quantity
      tracking.
- [x] Define cancellation, reversal, refund, and write-off rules.
- [x] Define whether reports use cash basis, accrual basis, or both.
- [x] Document assumptions and unresolved questions.

### Deliverables

- Approved MVP requirements.
- Domain glossary.
- Initial architecture decision records (ADRs).
- Initial entity relationship diagram.

### Exit criteria

- No unresolved ambiguity in the core sale-to-receivable-to-payment
  flow.
- Financial status transitions are documented.
- The MVP backlog is prioritized.

---

## Phase 1 --- Repository and local development environment

### Tasks

- [x] Create a Git repository with `frontend/`, `backend/`,
      `infrastructure/`, and `docs/`.
- [x] Add root-level `.gitignore`, `.editorconfig`, and
      `.env.example`.
- [x] Add Docker Compose for PostgreSQL.
- [x] Configure persistent database storage and health checks.
- [x] Create the Next.js application with TypeScript.
- [x] Create the Spring Boot application with the selected Java LTS
      version.
- [x] Add a backend health endpoint.
- [x] Add frontend and backend build instructions.
- [x] Add a basic CI workflow for builds and tests.

### Suggested repository layout

```text
financial-management-system/
├── frontend/
├── backend/
├── infrastructure/
│   ├── docker/
│   └── database/
├── docs/
├── docker-compose.yml
├── .env.example
├── .gitignore
└── README.md
```

### Exit criteria

- [x] PostgreSQL starts through Docker Compose.
- [x] Backend starts locally and connects to PostgreSQL.
- [x] Frontend starts locally.
- [x] No secrets are committed to Git.
- [x] A clean checkout can be built using documented instructions.

---

## Phase 2 --- Backend foundation and database migrations

### Tasks

- [x] Organize backend packages by business domain or feature.
- [x] Configure Spring Web, Spring Data JPA, Bean Validation, and
      Spring Security.
- [x] Configure PostgreSQL connection settings through environment
      variables.
- [x] Configure Flyway and create the first migration.
- [x] Establish common API response and error-handling conventions.
- [x] Add request validation and consistent HTTP status codes.
- [x] Add pagination, sorting, and filtering conventions.
- [x] Generate OpenAPI documentation with Springdoc.
- [x] Add structured application logging.
- [x] Add unit and integration test conventions.

### Initial database conventions

- Use primary keys consistently (UUID is a reasonable default).
- Use `NUMERIC(19,2)` or an explicitly chosen precision for monetary
  values.
- Store timestamps consistently; display them using the configured
  business timezone.
- Add `created_at`, `updated_at`, and, where appropriate, `created_by`
  and `updated_by`.
- Use foreign keys and indexes for important relationships and lookup
  paths.
- Use migrations for every schema change; do not rely on Hibernate
  schema auto-update in production.

### Exit criteria

- [x] Flyway applies migrations to a clean database.
- [x] Application fails clearly when required configuration is
      missing.
- [x] API documentation is accessible.
- [x] Global validation and exception handling are tested.

---

## Phase 3 --- Authentication, authorization, and company settings

### Tasks

- [x] Create user and role models.
- [x] Implement login and secure password hashing (Argon2).
- [x] Implement access-token and refresh-token handling, including rotation and revocation.
- [x] Protect backend endpoints by default.
- [x] Implement role-based access control (RBAC).
- [x] Add user activation/deactivation.
- [x] Create company settings for legal name, display name, currency, timezone, and contact details.
- [x] Add audit events for authentication and permission-sensitive actions.
- [x] Build frontend login, logout, and protected-route behavior.

### Security checks

- [x] Passwords are never stored or logged in plain text.
- [x] Tokens are not exposed in URLs or application logs.
- [x] Authorization is enforced by the backend, not only by frontend visibility.
- [x] Login and token endpoints have appropriate rate limits.
- [x] Secrets are supplied through environment variables or a secret manager.

### Exit criteria

- [x] Unauthenticated users cannot access protected endpoints.
- [x] Users cannot perform actions outside their assigned permissions.
- [x] Login and logout work in the frontend.
- [x] Security tests cover representative allowed and denied actions.

---

## Phase 4 --- Core master data

Implement these modules before sales so transactions can reference
consistent records.

### Customers

- [x] Create, view, update, and deactivate customers.
- [x] Store contact information and optional billing details.
- [x] Support search, filters, sorting, and pagination.
- [x] Validate required fields and unique identifiers where
      applicable.

### Suppliers

- [x] Create, view, update, and deactivate suppliers.
- [x] Store contact and payment details.
- [x] Support search and filtering.

### Products and services

- [x] Create products and services.
- [x] Store the fields applicable to each catalog item type: - Product: `code`, `description`, `ncm`, `cst_csosn`, `cfop`,
      `unit`, stock `quantity`, `unit_price`, `total_price`,
      `discount`, `icms_base`, `icms_value`, and `ipi_value`. - Service: `code`, `description`, `unit_price`, `total_price`,
      `discount`, `issqn_base`, and `issqn_value`.
- [x] Store fiscal codes as strings, monetary values and quantities as
      exact decimals, and unavailable or non-applicable values as null.
- [x] Import/extract invoice line items as separate product/service lines,
      including service quantities, while preserving the original invoice
      description (source format and parser are deferred; catalog
      descriptions are retained verbatim).
- [x] Implement required MVP quantity tracking and stock movement
      history for physical products; services do not track quantities.

### Frontend tasks

- [x] Create list, detail, create, and edit screens.
- [x] Add reusable form controls and validation.
- [x] Provide clear empty, loading, and error states.

### Exit criteria

- [x] CRUD operations work through the API and UI.
- [x] Validation and permission tests pass.
- [x] Records can be searched and paginated.
- [x] Deactivation does not break historical transactions.
- [x] Import/extract invoice line items as separate product/service lines, including service quantities, while preserving the original invoice description (source format and parser are deferred; catalog descriptions are retained verbatim).

---

## Phase 5 --- Sales and accounts receivable

### Domain rules to settle first

- A sale is not the same thing as a payment.
- A receivable represents an amount expected to be collected.
- A payment records money actually received.
- A sale may generate one or more receivable installments.
- Partial payments must reduce the outstanding balance without losing
  payment history.

### Tasks

- [x] Define sale and sale-item entities.
- [x] Implement sale creation with customer and item validation.
- [x] Calculate totals on the backend.
- [x] Define discounts and additional charges.
- [x] Generate receivable records from sales.
- [x] Support due dates and installment schedules.
- [x] Track statuses such as draft, open, partially paid, paid, overdue, cancelled, and written off, as appropriate.
- [x] Prevent invalid state transitions.
- [x] Add transaction boundaries so sale and receivable creation succeed or fail together.
- [x] Build sales and receivables screens.

### Exit criteria

- [x] A valid sale creates the expected receivable records.
- [x] Invalid sales do not leave partial database records.
- [x] Totals are calculated and validated on the backend.
- [x] Receivable balances and statuses are covered by automated tests.

---

## Phase 6 --- Expenses and accounts payable

### Tasks

- [x] Define expense and payable entities.
- [x] Record expense category, supplier, amount, issue date, and due date.
- [x] Support recurring expenses only if included in the approved MVP.
- [x] Track open, partially paid, paid, overdue, and cancelled states.
- [x] Register payments against payables.
- [x] Support attachments with file type, size, and access controls.
- [x] Build expense and payable screens.

### Exit criteria

- [x] Expenses can be recorded and linked to payables.
- [x] Payable balances are accurate after full and partial payments.
- [x] Historical records remain available after cancellation.
- [x] Attachments are access-controlled and validated.

---

## Phase 7 --- Payments, cash flow, and financial integrity

This phase is critical. Do not treat a status update as a substitute for
a financial transaction.

### Tasks

- [x] Implement a payment entity with amount, date, method, reference, and related receivable/payable.
- [x] Support full and partial payments.
- [x] Validate that payment amounts do not exceed outstanding balances
      unless an explicit overpayment/refund workflow is designed.
- [x] Use database transactions for payment posting.
- [x] Implement reversal/refund workflows with reason, user,
      timestamp, and audit event.
- [x] Make payment posting idempotent to prevent duplicate processing.
- [x] Define how cash accounts or payment channels are represented.
- [x] Implement cash-flow queries and summaries.
- [x] Reconcile receivable/payable balances against their payment records.

### Required financial tests

- [x] Full payment closes the balance.
- [x] Partial payment reduces the balance correctly.
- [x] Multiple partial payments produce the correct remaining balance.
- [x] Duplicate requests do not duplicate payments.
- [x] Reversal restores the correct outstanding balance.
- [x] Concurrent payment attempts cannot overpay due to race
      conditions.
- [x] Rounding and decimal precision are consistent.

### Exit criteria

- [x] Every balance can be explained from its source transactions.
- [x] Financial operations are atomic and auditable.
- [x] Cash-flow totals reconcile with posted transactions under the
      documented accounting basis.

---

## Phase 8 --- Frontend dashboard and end-to-end workflows

Build the frontend around working backend capabilities.

### Tasks

- [x] Establish application layout, navigation, and responsive
      behavior.
- [x] Create dashboard cards for receivables, payables, overdue
      amounts, and cash position.
- [x] Add date-range filters and clear definitions for each metric.
- [x] Build customer, supplier, product, sales, expense, and payment
      workflows.
- [x] Add tables with pagination, sorting, and filters.
- [x] Add accessible forms and confirmation dialogs for destructive or
      irreversible actions.
- [x] Handle loading, empty, validation, and API error states.
- [x] Add end-to-end tests for the main user journeys.

### Exit criteria

- [x] A user can complete the core workflows without using API tools
      directly.
- [x] Dashboard figures match backend reports for the same filters.
- [x] Responsive layouts work at the agreed screen sizes.
- [x] Critical workflows have end-to-end coverage.

---

## Phase 9 --- Negotiations, collection history, and reminders

### Negotiation and follow-up tasks

- [ ] Create negotiation records linked to customers and receivables.
- [ ] Store notes, dates, responsible users, outcomes, and next
      follow-up dates.
- [ ] Preserve a chronological interaction history.
- [ ] Support controlled attachment access.
- [ ] Add filters for pending follow-ups and overdue negotiations.

### Reminder tasks

- [ ] Implement configurable reminder rules.
- [ ] Suggested defaults: 3 days before due date, on the due date, 3
      days overdue, and 7 days overdue.
- [ ] Allow manual reminders.
- [ ] Add email integration.
- [ ] Add WhatsApp Business Cloud API integration only after account,
      template, consent, and policy requirements are confirmed.
- [ ] Store delivery attempts, provider responses, timestamps, and
      failure reasons.
- [ ] Add retries with backoff and deduplication.
- [ ] Do not send reminders for paid, cancelled, or otherwise
      ineligible receivables.
- [ ] Provide notification preferences and opt-out handling where
      applicable.

### Exit criteria

- [ ] Reminders are not duplicated by retries or repeated scheduler
      runs.
- [ ] Delivery history is visible to authorized users.
- [ ] Paid and cancelled receivables are excluded.
- [ ] Failures can be investigated and safely retried.

---

## Phase 10 --- Internal payroll statements and reporting

### Internal payroll statements

- [ ] Confirm the exact fields required for internal payment
      statements.
- [ ] Define employee/recipient records and payment-period records.
- [ ] Generate PDF statements.
- [ ] Restrict access to payroll-related information.
- [ ] Record generation and correction history.

**Scope boundary:** the initial feature is for internal payment
statements only. Do not present it as a compliant Brazilian payroll
engine. CLT calculations, INSS, IRRF, FGTS, eSocial, and other statutory
obligations require separate validated requirements and specialist
review.

### Reports and exports

- [ ] Receivables by status and due date.
- [ ] Payables by status and due date.
- [ ] Income and expense summaries.
- [ ] Cash-flow report.
- [ ] Sales report.
- [ ] Customer and supplier summaries.
- [ ] Export to PDF, XLSX, and CSV.
- [ ] Apply permission checks to report data and generated files.
- [ ] Test totals, date filters, and export consistency.

### Exit criteria

- [ ] PDF statements and reports render correctly.
- [ ] Exported totals match the underlying filtered data.
- [ ] Sensitive reports are accessible only to authorized roles.
- [ ] Payroll limitations are clearly documented in the UI and
      documentation.

---

## Phase 11 --- Production hardening and MVP release

### Security and privacy

- [ ] Enforce HTTPS in production.
- [ ] Review authentication, authorization, session/token handling,
      and rate limits.
- [ ] Validate all inputs and uploaded files.
- [ ] Protect against injection, insecure direct object references,
      and unauthorized data access.
- [ ] Avoid logging personal, financial, or authentication secrets.
- [ ] Review data retention, consent, and LGPD obligations with
      appropriate expertise.
- [ ] Perform dependency and container image scans.

### Reliability and operations

- [ ] Configure automated database backups.
- [ ] Test database restoration, not only backup creation.
- [ ] Configure health checks and application monitoring.
- [ ] Centralize logs and define alerting for critical failures.
- [ ] Configure production environment variables and secrets.
- [ ] Document deployment and rollback procedures.
- [ ] Test migrations against a production-like database.
- [ ] Define support and incident-response procedures.

### Release checklist

- [ ] All MVP acceptance criteria pass.
- [ ] Critical automated tests pass in CI.
- [ ] No known critical or high-severity security issues remain
      unresolved.
- [ ] Backup and restore have been tested.
- [ ] Production deployment and rollback have been rehearsed.
- [ ] User documentation and operational runbooks are available.

---

## 4. MVP scope and deferred features

### Recommended MVP

The following delivery order prioritizes dependencies and business
value. Every item below remains in the MVP; lower priority does not mean
deferred. Add audit events as each sensitive workflow is implemented.

1. **P0 — Foundation:** authentication, backend-enforced roles and
   permissions, company settings, database migrations, and audit
   foundations.
2. **P1 — Master data and stock:** customers, suppliers, products and
   services, plus quantity tracking and movement history for physical
   products.
3. **P2 — Sales and collection:** sales, receivables/installments,
   incoming payments, allocations, partial settlement, and the agreed
   cancellation, refund, reversal, and write-off handling.
4. **P3 — Expenses and disbursements:** expense records, payables,
   outgoing payments, partial settlement, and reconciliation.
5. **P4 — Operational visibility and remaining MVP workflows:** cash
   movement and cash/accrual reports, dashboard, exports, negotiations,
   payment reminders, and internal employee payment statements.

Within each priority, implement vertical slices with migrations,
backend validation, authorization, tests, and UI states. Do not start a
dependent priority until its financial invariants and acceptance
criteria are documented.

### Defer until after the MVP

- Advanced inventory and stock valuation.
- Complex recurring billing.
- Automated bank reconciliation and bank integrations.
- Advanced accounting or tax compliance.
- Statutory payroll and eSocial.
- Multi-tenant SaaS billing and tenant administration.
- Advanced analytics and forecasting.
- Complex approval workflows.

Only move a deferred feature into the MVP after its business rules,
compliance needs, and acceptance criteria are documented.

---

## 5. Definition of Done

A feature is complete only when all applicable items are satisfied:

- [ ] Business rules and acceptance criteria are documented.
- [ ] Database migration is committed.
- [ ] Backend validation and authorization are implemented.
- [ ] API documentation is updated.
- [ ] Unit and integration tests pass.
- [ ] Frontend states (loading, empty, success, error) are
      implemented.
- [ ] Accessibility and responsive behavior are checked.
- [ ] Audit requirements are implemented.
- [ ] Logs do not expose secrets or unnecessary personal data.
- [ ] Documentation and examples are updated.
- [ ] CI build and tests pass.

For financial features, also verify decimal precision, transaction
boundaries, idempotency, reversals, and reconciliation.

---

## 6. Suggested issue and branch workflow

### Issue template

For each task, record:

- **Title**
- **Business objective**
- **Scope**
- **Out of scope**
- **Dependencies**
- **API and database impact**
- **Acceptance criteria**
- **Test cases**
- **Security and audit considerations**

### Branch naming

```text
feature/<short-description>
bugfix/<short-description>
chore/<short-description>
docs/<short-description>
```

### Pull request checklist

- [ ] Scope is focused and linked to an issue.
- [ ] Tests cover the changed behavior.
- [ ] Migrations are backward-conscious and reviewed.
- [ ] API and documentation changes are included.
- [ ] No secrets or production data are committed.
- [ ] Financial changes include reconciliation and reversal
      considerations.

---

## 7. Instructions for an AI coding agent

Use the following operating instructions when asking an AI coding agent
to implement the project:

1.  Read the root `README.md` and every relevant file in `docs/` before
    changing code.
2.  Treat this roadmap and the approved requirements as the source of
    truth.
3.  Work on **one phase or one clearly bounded vertical slice at a
    time**.
4.  Before implementation, summarize the scope, assumptions, affected
    files, schema changes, API changes, risks, and test plan.
5.  Ask for approval when a decision changes financial behavior,
    security boundaries, data retention, or the approved scope.
6.  Do not invent tax, payroll, or accounting rules.
7.  Do not generate the entire application in one pass.
8.  Implement migrations, tests, and documentation alongside each
    feature.
9.  Run the relevant tests and builds before reporting completion.
10. At the end of each phase, report completed work, changed files, test
    results, known limitations, and the next recommended task.
11. Keep the application runnable after every phase.
12. Do not mark a task complete when tests have not been run or a
    required integration is only mocked.

### First task for the coding agent

> Read `README.md` and all files in `docs/`. Review this roadmap. Do not
> implement business modules yet. First inspect the repository, identify
> missing decisions or inconsistencies, propose the target architecture
> and initial PostgreSQL entity relationship model, and produce a Phase
> 1 implementation plan. Include risks, assumptions, migration strategy,
> local development commands, and acceptance criteria. Wait for approval
> before making code changes.

---

## 8. Project progress tracker

Use this section as the top-level progress checklist. Keep detailed task
status in your issue tracker.

- [x] Phase 0 --- Requirements and architecture approved
- [x] Phase 1 --- Repository and local environment
- [x] Phase 2 --- Backend foundation and migrations
- [x] Phase 3 --- Authentication and authorization
- [x] Phase 4 --- Core master data
- [x] Phase 5 --- Sales and receivables
- [x] Phase 6 --- Expenses and payables
- [x] Phase 7 --- Payments and cash flow
- [x] Phase 8 --- Frontend end-to-end workflows
- [ ] Phase 9 --- Negotiations and reminders
- [ ] Phase 10 --- Payroll statements and reports
- [ ] Phase 11 --- Production hardening and MVP release

**Recommended starting point:** complete Phase 0, then Phase 1. Do not
begin with dashboard charts or advanced modules. Establish the domain
model, financial invariants, database migrations, and a runnable
development environment first.

---

## 9. Granular task breakdown

Use these smaller checkboxes to track implementation work. The original
phase tasks above remain as scope summaries. Keep an original phase task
open until all relevant subtasks below are complete. Existing completed
(`[x]`) items in the original roadmap are intentionally preserved.

### Phase 0 --- Requirements, domain rules, and architecture

#### Scope and decisions

- [x] Read the root `README.md`.
- [x] List the files currently present in `docs/`.
- [x] Review each relevant document in `docs/`.
- [x] Create a list of features included in the MVP.
- [x] Create a list of features explicitly deferred from the MVP.
- [x] Record the initial user roles.
- [x] List the actions each role is allowed to perform.
- [x] Confirm the business timezone is `America/Sao_Paulo`.
- [x] Confirm the default currency is `BRL`.
- [x] Document currency formatting and decimal precision.
- [x] Write a glossary entry for sale.
- [x] Write a glossary entry for receivable.
- [x] Write a glossary entry for payable.
- [x] Write a glossary entry for expense.
- [x] Write a glossary entry for payment.
- [x] Write a glossary entry for cash movement.
- [x] Include inventory quantity tracking in the MVP.
- [x] Allow transaction cancellation only by explicit request.
- [x] Reverse posted transactions only by explicit request.
- [x] Represent refunds with a field indicating that a transaction is a refund.
- [x] Represent write-offs with a field indicating that a transaction is a write-off.
- [x] Support both cash-basis and accrual-basis reporting.
- [x] Record unresolved questions and assumptions in a dedicated observations field.

#### Architecture and approval

- [x] Draft the initial system context diagram.
- [x] Draft the initial backend module/package structure.
- [x] Draft the initial entity relationship diagram.
- [x] Document the sale-to-receivable-to-payment lifecycle.
- [x] Document valid financial status transitions.
- [x] Write ADRs for decisions that affect architecture.
- [x] Prioritize the MVP backlog.
- [x] Review and approve the requirements and architecture. Approved.

### Phase 2 --- Backend foundation and database migrations

#### Backend structure and configuration

- [x] Inspect the current backend package structure.
- [x] Create packages organized by business domain or feature.
- [x] Add/configure Spring Web.
- [x] Add/configure Spring Data JPA.
- [x] Add/configure Bean Validation.
- [x] Add/configure Spring Security.
- [x] Move database connection values to environment variables.
- [x] Document required database environment variables.
- [x] Configure Flyway in the application.
- [x] Configure migration locations and naming conventions.
- [x] Create the first Flyway migration.
- [x] Verify the migration against an empty PostgreSQL database.
- [x] Disable Hibernate schema auto-update for production profiles.

#### API conventions and observability

- [x] Define the standard success response format.
- [x] Define the standard API error response format.
- [x] Implement global exception handling.
- [x] Add validation for request DTOs.
- [x] Map validation failures to consistent HTTP status codes.
- [x] Define pagination request parameters.
- [x] Define sorting request parameters.
- [x] Define filtering conventions.
- [x] Add Springdoc/OpenAPI.
- [x] Verify the OpenAPI page is accessible.
- [x] Configure structured application logging.
- [x] Review logs to ensure secrets are not exposed. No application log
      statements include passwords, tokens, request bodies, or
      authorization headers; the global handler logs the request URI and
      full stack trace for unexpected exceptions, so exception messages
      must not contain secrets.

#### Database conventions and tests

- [x] Choose and document the primary-key strategy.
- [x] Define the monetary precision and scale.
- [x] Define timestamp storage conventions.
- [x] Configure business-timezone display behavior.
- [x] Define common audit columns.
- [x] Add foreign keys for core relationships.
- [x] Add indexes for expected lookup paths.
- [x] Create a test profile and test database configuration.
- [x] Add a unit-test example for a service.
- [x] Add an integration-test example for a repository/API.
- [x] Test migration execution on a clean database.
- [x] Test startup failure when required configuration is missing.
- [x] Test global validation and exception handling.

### Phase 3 --- Authentication, authorization, and company settings

#### Identity and authentication

- [x] Define the user entity fields.
- [x] Define the role entity and user-role relationship.
- [x] Create the user database migration.
- [x] Create the role database migration.
- [x] Implement password hashing with Argon2.
- [x] Implement the login endpoint.
- [x] Implement access-token generation and validation.
- [x] Implement refresh-token generation.
- [x] Implement refresh-token rotation.
- [x] Implement refresh-token revocation.
- [x] Implement logout/token revocation behavior.
- [x] Add rate limiting to login and token endpoints.
- [x] Ensure passwords and tokens are never logged.

#### Authorization and company settings

- [x] Configure backend endpoints to require authentication by default.
- [x] Implement role-based authorization rules.
- [x] Add user activation.
- [x] Add user deactivation.
- [x] Create the company settings entity.
- [x] Add legal name and display name fields.
- [x] Add currency and timezone fields.
- [x] Add company contact fields.
- [x] Create the company settings migration.
- [x] Implement company settings read/update endpoints.
- [x] Record audit events for successful/failed login, logout, company settings changes, user activation/deactivation, and account creation/update/deletion.
- [x] Record audit events for permission-sensitive actions. Events capture actor, action, resource type/ID, and timestamp without storing request bodies, passwords, tokens, or personal payloads.

#### Frontend and security verification

- [x] Build the login page.
- [x] Connect the login form to the backend.
- [x] Implement frontend logout.
- [x] Implement protected-route behavior.
- [x] Display authentication errors safely. (toastify react)
- [x] Test unauthenticated access to protected endpoints.
- [x] Test allowed actions for each role.
- [x] Test denied actions for roles restricted by the current permission model.
- [x] Verify backend authorization works independently of UI visibility.

### Phase 4 --- Core master data

#### Customers

- [x] Define customer fields and required/optional rules.
- [x] Create the customer Flyway migration.
- [x] Implement customer creation.
- [x] Implement customer details retrieval.
- [x] Implement customer update.
- [x] Implement customer deactivation.
- [x] Add customer search.
- [x] Add customer filters.
- [x] Add customer sorting and pagination.
- [x] Validate required customer fields.
- [x] Validate unique identifiers when applicable.
- [x] Build the customer list screen.
- [x] Build the customer detail screen.
- [x] Build the customer create/edit form.

#### Suppliers

- [x] Define supplier fields and required/optional rules.
- [x] Create the supplier Flyway migration.
- [x] Implement supplier creation.
- [x] Implement supplier details retrieval.
- [x] Implement supplier update.
- [x] Implement supplier deactivation.
- [x] Add supplier search and filters.
- [x] Add supplier pagination and sorting.
- [x] Build the supplier list screen.
- [x] Build the supplier create/edit form.

#### Products and services

- [ ] Define product and service fields.
- [ ] Decide the SKU/code uniqueness rule.
- [ ] Define supported units of measure.
- [ ] Create the product/service migration.
- [ ] Implement product creation and retrieval.
- [ ] Implement product update and deactivation.
- [ ] Implement service creation and retrieval.
- [ ] Implement service update and deactivation.
- [ ] Store description, code/SKU, unit, price, and active status.
- [ ] Confirm whether tax-related fields are in scope.
- [ ] Keep inventory tracking separate unless approved for the MVP.
- [ ] Build product/service list and form screens.

#### Shared frontend and quality

- [ ] Create reusable form controls.
- [ ] Add client-side form validation.
- [ ] Add server-side validation error display.
- [ ] Implement loading states.
- [ ] Implement empty states.
- [ ] Implement error states.
- [ ] Test CRUD permissions for each master-data module.
- [ ] Test search and pagination.
- [ ] Verify deactivated records remain available to historical transactions.

### Phase 5 --- Sales and accounts receivable

#### Domain model and sale creation

- [x] Define sale fields and lifecycle statuses.
- [x] Define sale-item fields and relationships.
- [x] Create sale and sale-item migrations.
- [x] Define which customer states permit a sale.
- [x] Define which product/service states permit a sale.
- [x] Implement sale creation request validation.
- [x] Implement customer validation during sale creation.
- [x] Implement item and quantity validation.
- [x] Calculate line totals on the backend.
- [x] Calculate discounts on the backend.
- [x] Calculate additional charges on the backend.
- [x] Calculate the final sale total on the backend.
- [x] Add tests for total calculations and rounding.

#### Receivables and installments

- [x] Define receivable fields and statuses.
- [x] Create the receivable migration.
- [x] Define installment schedule fields and rules.
- [x] Implement receivable generation from a sale.
- [x] Implement single-payment-term receivables.
- [x] Implement installment-based receivables.
- [x] Validate due dates and installment amounts.
- [x] Define valid receivable status transitions.
- [x] Prevent invalid status transitions in the service layer.
- [x] Wrap sale and receivable creation in one database transaction.

#### Frontend and verification

- [x] Build the sale creation screen.
- [x] Add customer selection to the sale form.
- [x] Add product/service selection to the sale form.
- [x] Add quantity and price entry.
- [x] Display backend-calculated totals.
- [x] Build the sales list and detail screens.
- [x] Build the receivables list and detail screens.
- [x] Test that a valid sale creates the expected receivables.
- [x] Test that invalid sales leave no partial records.
- [x] Test receivable balances and status transitions.

### Phase 6 --- Expenses and accounts payable

- [ ] Define expense fields and categories.
- [ ] Define payable fields and statuses.
- [ ] Create expense and payable migrations.
- [ ] Define the relationship between an expense and its payable.
- [ ] Implement expense creation.
- [ ] Implement expense retrieval and update rules.
- [ ] Implement supplier association.
- [ ] Implement issue-date and due-date validation.
- [ ] Implement expense category selection.
- [ ] Implement payable creation from an expense.
- [ ] Decide whether recurring expenses are included in the MVP.
- [ ] If approved, define recurring expense frequency and generation rules.
- [ ] Implement payable status transitions.
- [ ] Implement full payment registration against a payable.
- [ ] Implement partial payment registration against a payable.
- [ ] Define permitted attachment file types.
- [ ] Define maximum attachment size.
- [ ] Implement attachment upload validation.
- [ ] Enforce attachment access permissions.
- [ ] Build expense list and detail screens.
- [ ] Build expense create/edit forms.
- [ ] Build payable list and detail screens.
- [ ] Test full and partial payable balances.
- [ ] Test that cancelled records remain in financial history.
- [ ] Test attachment validation and authorization.

### Phase 7 --- Payments, cash flow, and financial integrity

#### Payment model and posting

- [ ] Define payment fields and supported payment methods.
- [ ] Define payment relationships to receivables and payables.
- [ ] Create the payment migration.
- [ ] Implement payment creation validation.
- [ ] Implement payment posting for receivables.
- [ ] Implement payment posting for payables.
- [ ] Support full settlement.
- [ ] Support partial settlement.
- [ ] Reject overpayments unless an approved workflow permits them.
- [ ] Wrap payment posting in a database transaction.
- [ ] Add idempotency keys or an equivalent duplicate-prevention strategy.
- [ ] Test duplicate payment requests.
- [ ] Define cash account/payment-channel representation.

#### Reversals, refunds, and reconciliation

- [ ] Define reversal reasons and required metadata.
- [ ] Implement payment reversal.
- [ ] Define refund behavior and its relationship to the original payment.
- [ ] Implement refund recording if in MVP scope.
- [ ] Record user and timestamp for reversals/refunds.
- [ ] Emit audit events for reversals/refunds.
- [ ] Implement receivable balance calculation from payment records.
- [ ] Implement payable balance calculation from payment records.
- [ ] Implement reconciliation checks between balances and payments.
- [ ] Protect concurrent payment posting from race conditions.
- [ ] Test rounding and decimal precision.

#### Cash flow

- [ ] Define cash-flow inclusion rules.
- [ ] Confirm the cash/accrual basis used by each view.
- [ ] Implement cash inflow queries.
- [ ] Implement cash outflow queries.
- [ ] Implement date-range filtering.
- [ ] Implement cash-flow summary calculations.
- [ ] Test that cash-flow totals reconcile with posted transactions.
- [ ] Verify every balance can be explained by source transactions.

### Phase 8 --- Frontend dashboard and end-to-end workflows

- [x] Create the authenticated application shell.
- [x] Implement primary navigation.
- [x] Implement responsive page layout.
- [x] Define dashboard metric formulas and date semantics.
- [x] Implement receivables dashboard card.
- [x] Implement payables dashboard card.
- [x] Implement overdue amounts dashboard card.
- [x] Implement cash position dashboard card.
- [x] Add dashboard date-range filters.
- [x] Connect dashboard cards to backend endpoints.
- [x] Implement customer workflows end to end.
- [x] Implement supplier workflows end to end.
- [x] Implement product/service workflows end to end.
- [x] Implement sales workflows end to end.
- [x] Implement expense workflows end to end.
- [x] Implement payment workflows end to end.
- [x] Add table pagination.
- [x] Add table sorting.
- [x] Add table filters.
- [x] Add accessible form labels and keyboard behavior.
- [x] Add confirmation dialogs for irreversible actions.
- [x] Implement loading, empty, validation, and API error states.
- [x] Add end-to-end tests for the main user journeys.
- [x] Compare dashboard figures with backend reports using identical filters.
- [x] Verify agreed responsive screen sizes.

### Phase 9 --- Negotiations, collection history, and reminders

#### Negotiation history

- [ ] Define negotiation fields and statuses.
- [ ] Create the negotiation migration.
- [ ] Link negotiations to customers.
- [ ] Link negotiations to receivables when applicable.
- [ ] Implement negotiation creation and editing rules.
- [ ] Store notes, interaction dates, responsible users, and outcomes.
- [ ] Store next follow-up dates.
- [ ] Display a chronological interaction timeline.
- [ ] Implement controlled attachment access.
- [ ] Add filters for pending follow-ups.
- [ ] Add filters for overdue negotiations.
- [ ] Test negotiation history retrieval by customer and status.

#### Reminder rules and delivery

- [ ] Define reminder configuration fields.
- [ ] Confirm the default reminder schedule.
- [ ] Implement the reminder rule for 3 days before due date.
- [ ] Implement the reminder rule on the due date.
- [ ] Implement the reminder rule 3 days after due date.
- [ ] Implement the reminder rule 7 days after due date.
- [ ] Implement manual reminder triggering.
- [ ] Select and configure an email provider.
- [ ] Implement email template rendering.
- [ ] Send a test email through the provider.
- [ ] Confirm WhatsApp Business account and API prerequisites.
- [ ] Confirm WhatsApp template approval and consent requirements.
- [ ] Implement WhatsApp integration only after prerequisites are approved.
- [ ] Persist each delivery attempt and provider response.
- [ ] Persist timestamps and failure reasons.
- [ ] Implement retry with backoff.
- [ ] Implement reminder deduplication.
- [ ] Exclude paid receivables.
- [ ] Exclude cancelled or otherwise ineligible receivables.
- [ ] Implement notification preferences and applicable opt-out handling.
- [ ] Display delivery history to authorized users.
- [ ] Test duplicate prevention across retries and scheduler runs.
- [ ] Test safe retry after provider failures.

### Phase 10 --- Internal payroll statements and reporting

#### Internal payroll statements

- [ ] Confirm the exact fields required in an internal statement.
- [ ] Define employee/recipient records.
- [ ] Define payment-period records.
- [ ] Define configurable internal calculation inputs.
- [ ] Create the required database migrations.
- [ ] Implement statement record creation.
- [ ] Implement statement retrieval.
- [ ] Generate a PDF statement.
- [ ] Restrict payroll data by role.
- [ ] Record statement generation history.
- [ ] Record correction history without silently overwriting prior statements.
- [ ] Add UI wording that identifies statements as internal documents.
- [ ] Document that statutory payroll calculations are out of scope.

#### Reports and exports

- [ ] Define filters for receivables reports.
- [ ] Implement receivables by status and due date.
- [ ] Define filters for payables reports.
- [ ] Implement payables by status and due date.
- [ ] Implement income summaries.
- [ ] Implement expense summaries.
- [ ] Implement cash-flow report.
- [ ] Implement sales report.
- [ ] Implement customer summary report.
- [ ] Implement supplier summary report.
- [ ] Implement PDF export.
- [ ] Implement XLSX export.
- [ ] Implement CSV export.
- [ ] Enforce permissions on report endpoints.
- [ ] Enforce permissions on generated files.
- [ ] Test date filters and report totals.
- [ ] Compare exported totals with the filtered on-screen results.
- [ ] Test PDF statement and report rendering.

### Phase 11 --- Production hardening and MVP release

#### Security and privacy

- [ ] Configure HTTPS for production.
- [ ] Review authentication configuration.
- [ ] Review authorization rules and object-level access.
- [ ] Review session and token handling.
- [ ] Review rate limits.
- [ ] Validate all API inputs.
- [ ] Validate uploaded file content and size.
- [ ] Review protection against injection.
- [ ] Review protection against insecure direct object references.
- [ ] Review access to customer and financial data.
- [ ] Review application logs for sensitive data exposure.
- [ ] Review data retention and consent requirements.
- [ ] Obtain appropriate review of LGPD obligations.
- [ ] Scan application dependencies.
- [ ] Scan container images.
- [ ] Resolve critical and high-severity findings.

#### Reliability and operations

- [ ] Configure automated database backups.
- [ ] Document backup frequency and retention.
- [ ] Perform a database restore test.
- [ ] Configure application health checks.
- [ ] Configure application monitoring.
- [ ] Centralize application logs.
- [ ] Define alerts for critical failures.
- [ ] Configure production environment variables.
- [ ] Configure production secrets management.
- [ ] Document deployment steps.
- [ ] Document rollback steps.
- [ ] Test migrations against a production-like database.
- [ ] Document support procedures.
- [ ] Document incident-response procedures.

#### Release

- [ ] Review all MVP acceptance criteria.
- [ ] Run the full critical automated test suite in CI.
- [ ] Confirm no unresolved critical/high security issues.
- [ ] Confirm backup and restore testing is successful.
- [ ] Rehearse production deployment.
- [ ] Rehearse rollback.
- [ ] Publish user documentation.
- [ ] Publish operational runbooks.
- [ ] Approve the MVP release.
