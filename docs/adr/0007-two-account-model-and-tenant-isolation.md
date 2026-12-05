# ADR 0007: Two-Account Model (`SYSTEM_ADMINISTRATOR` and `COMPANY`) and Multi-Company Tenant Isolation

## Status

Accepted

## Context

Earlier development milestones treated the system as a single-company application with employee/staff accounts (`users`, `roles`, `user_roles`), a `CUSTOMER` login role (`ADMINISTRATOR`, `CUSTOMER`, `SUPERUSER`), a legacy `/api/v1/auth/login` endpoint, a `companies.singleton_key` single-row table, and unscoped operational tables.

The authoritative platform roadmap supersedes those assumptions:
1. Exactly two authenticated principal types exist: `SYSTEM_ADMINISTRATOR` and `COMPANY`.
2. Customers (`customers`) and negotiation responsible persons (`responsible_name`) are strictly company-owned business records without login credentials or authentication roles.
3. No employee/staff login accounts exist in MVP; each tenant operates through its `COMPANY` account.
4. Multiple companies must coexist safely on shared PostgreSQL infrastructure with strict backend-enforced tenant isolation across reads, writes, nested associations, attachments on disk, native SQL reports, and scheduled jobs.

## Decisions

1. **Unified Principal Table (`auth_accounts`):**
   - `V22` creates `auth_accounts` with `account_type IN ('SYSTEM_ADMINISTRATOR', 'COMPANY')`, a case-insensitive unique index on `LOWER(email)`, and a database `CHECK` constraint enforcing `(account_type = 'SYSTEM_ADMINISTRATOR' AND company_id IS NULL)` OR `(account_type = 'COMPANY' AND company_id IS NOT NULL)` with a 1:1 `UNIQUE` FK `company_id -> companies(id)`.
   - `refresh_tokens` and `audit_events` reference `auth_accounts(id)`. `V25` repoints remaining actor FKs to `auth_accounts(id)` and drops `accounts`, `user_roles`, `roles`, and `users`.

2. **Separate Login Endpoints and Strict Boundary Enforcement:**
   - Company login: `POST /api/v1/auth/company/login` (rejects non-company or inactive companies/accounts).
   - System administrator login: `POST /api/v1/auth/admin/login` (rejects non-admin or inactive accounts).
   - Shared session endpoints: `POST /api/v1/auth/refresh` (rotating refresh token) and `POST /api/v1/auth/logout`.
   - `AuthTokenConfiguration.jwtDecoder` validates `sid`, active `refresh_tokens`, active `auth_accounts`, matching `account_type` / `company_id` JWT claims, and `companies.is_active = TRUE` on every authenticated request, immediately invalidating active access tokens when a company is deactivated or its password is reset.
   - `SecurityConfig` restricts `/api/v1/admin/**` to `ROLE_SYSTEM_ADMINISTRATOR`, restricts `/api/v1/company/**` and all operational routes to `ROLE_COMPANY`, and denies unmapped routes via `.anyRequest().denyAll()`. `SYSTEM_ADMINISTRATOR` cannot query company operational tables through API endpoints (`403 Forbidden`).

3. **Multi-Company Tenant Isolation in Schema, Application, Storage, Reports, and Schedulers:**
   - `V23` adds `company_id UUID NOT NULL REFERENCES companies(id)` to every company-owned operational table (including `birds` and `fiscal_issuer_settings`, dropping `fiscal_issuer_settings.singleton_key`), and converts `negotiations.responsible_user_id` / `negotiation_interactions.responsible_user_id` into plain `responsible_name VARCHAR(255) NOT NULL`.
   - `V24` adds composite unique keys `(company_id, id)` on parent tables and composite foreign keys `(company_id, <parent_id>)` on child tables, and scopes unique constraints per company (`customers` CPF/legacy document, `suppliers` tax document, `products` code, `expense_categories` name, `cash_accounts` name, `payments` idempotency key, `notification_preferences`, `reminder_rules`, `reminders` deduplication key, and `birds` band number).
   - Controllers derive `companyId` strictly from the verified JWT via `PrincipalResolver.requireCompany(authentication)`, never from request parameters or payloads.
   - `LocalFileAttachmentStorage` partitions expense attachments on disk as `<root>/<companyId>/<storageKey>` with canonical path-traversal checks.
   - `ReportService` requires `companyId` and filters every native SQL query (including both branches of `UNION ALL` reports) by `company_id = ?`.
   - `ReminderService.processQueue()` iterates active companies independently using each company's configured timezone.

4. **Safe Bootstrap and Removal of Hardcoded Dev Credentials:**
   - Removed legacy `dev@financial.com` seed credentials (`SystemAdminBootstrapService.verifyProductionSafety()` explicitly blocks startup if an active `dev@financial.com` exists in `production`).
   - Initial `SYSTEM_ADMINISTRATOR` credentials are bootstrapped from environment variables (`APP_BOOTSTRAP_SYSTEM_ADMIN_*`) or CLI flags (`--app.bootstrap.system-admin=true`).
   - Company default data (`expense_categories`, `cash_accounts`, `reminder_rules`) is seeded automatically via `CompanyDefaultsInitializer` whenever `SYSTEM_ADMINISTRATOR` creates a company.

## Consequences

- Cross-tenant object references are rejected both in application services (`404 Not Found` / resource scoping) and at the PostgreSQL constraint layer (`V24` composite foreign keys).
- Dual frontend portals (`/login` for `COMPANY` operational workspace and `/admin/login` + `/admin/companies` for `SYSTEM_ADMINISTRATOR`) isolate navigation and routes per account type, backed by backend authorization checks.

## Subsequent updates (through V30)

- **Removed modules:** `negotiations`, `payroll`, and standalone `supplier` REST/UI code were later removed from the application (`SupplierModel`/`SupplierRepository` remain internally for legacy expense and report linkage; `negotiation*` and `payroll_*` tables remain only as historical migration artifacts).
- **Local dev seed vs. production safety:** `V26__Seed_development_system_admin.sql` remains for local development convenience only; `SystemAdminBootstrapService.verifyProductionSafety()` continues to abort startup in the `production` profile if an active `dev@financial.com` account exists.
- **Tenant isolation extension (`V28`–`V30`):** Composite `(company_id, ...)` foreign keys, per-company rate limiting (`WhatsAppRateLimitInterceptor`), AES-256-GCM token encryption (`WhatsAppTokenCipher`), and `<storage-dir>/<companyId>/` filesystem partitioning extend the same tenant-isolation model to `reminder_attachments` and all `whatsapp_*` tables and media.
