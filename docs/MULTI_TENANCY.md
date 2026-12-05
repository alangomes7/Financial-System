# Multi-Tenancy and Data Isolation

## Current model

The application uses a shared PostgreSQL database and shared schema (`public`). `companies` is the tenant root table. `auth_accounts.company_id` maps a `COMPANY` account `1:1` to one company; a `SYSTEM_ADMINISTRATOR` account has `company_id IS NULL`. Operational tables enforce a mandatory `company_id NOT NULL` foreign key introduced in `V23` (and extended in `V28`–`V30`).

The isolation design spans four layers:

1. **JWT & session validation:** `AuthTokenConfiguration` validates the HS256 JWT, `sid` session status, account status, and owning company's `is_active` flag on every request.
2. **Controller & service scoping:** Controllers extract `companyId` strictly via `PrincipalResolver.requireCompany` and pass it into repositories, reports, rate-limit buckets (`WhatsAppRateLimitInterceptor`), and async jobs.
3. **Database composite foreign keys & scoped indexes:** `V24` and `V28`–`V30` enforce `UNIQUE (company_id, id)` parent constraints, composite foreign keys such as `(company_id, customer_id)` and `(company_id, sale_id)`, and company-scoped unique indexes such as `(company_id, cpf)` and `(company_id, idempotency_key)`.
4. **Private filesystem isolation:** `LocalFileAttachmentStorage` partitions expense attachments, reminder attachments, and WhatsApp media under `<APP_ATTACHMENTS_STORAGE_DIR>/<companyId>/<storageKey>` with canonical path-traversal checks.

```mermaid
erDiagram
  COMPANIES ||--|| AUTH_ACCOUNTS : owns
  COMPANIES ||--o{ CUSTOMERS : owns
  COMPANIES ||--o{ PRODUCTS : owns
  COMPANIES ||--o{ SALES : owns
  SALES }o--|| CUSTOMERS : references
  SALES ||--o{ SALE_ITEMS : contains
  PRODUCTS ||--o{ SALE_ITEMS : included
  COMPANIES ||--o{ EXPENSES : owns
  EXPENSES ||--o| ACCOUNTS_PAYABLE : creates
  COMPANIES ||--o| WHATSAPP_INTEGRATIONS : connects
  COMPANIES ||--o{ WHATSAPP_MESSAGES : queues
```

## Evidence and risks

`V23` adds `company_id` to operational tables; `V24` adds tenant-leading indexes and composite foreign keys; `V25` repoints audit actors to `auth_accounts`; `V28`–`V30` carry the same composite `(company_id, ...)` constraints to `reminder_attachments`, `whatsapp_integrations`, `whatsapp_messages`, `whatsapp_media`, `whatsapp_templates`, and `notification_preferences`. `TenantIsolationIntegrationTest` tests cross-tenant isolation across API workflows.

Remaining operational risks: every new company-owned table, repository query, report SQL query, attachment path, and background job (including `WhatsAppOutboxProcessor` and `WhatsAppWebhookProcessor`) must preserve `company_id` scoping. Local attachment/media directories require deployment-level filesystem isolation and backups. PostgreSQL row-level security (RLS) is not configured, so an application or privileged SQL defect could bypass tenant checks without defense-in-depth RLS.

See [User Roles and Permissions](USER_ROLES_AND_PERMISSIONS.md), [Database](database.md), [Security](SECURITY.md), and [WhatsApp Integration](whatsapp-integration.md).
