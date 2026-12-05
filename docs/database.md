# Database

PostgreSQL 17 (`postgres:17-alpine`) is the system of record. Flyway applies migrations in `backend/src/main/resources/db/migration` (`V1`–`V30`); Hibernate validates the resulting schema (`ddl-auto: validate`) rather than generating DDL.

## Core tables and relationships

`companies` is the tenant root owning `auth_accounts` (`COMPANY` accounts; `SYSTEM_ADMINISTRATOR` accounts have `company_id IS NULL`) and all operational records across 39 active tables:

- **Auth, tenancy, and audit:** `companies`, `auth_accounts`, `refresh_tokens`, `audit_events`.
- **Customers and suppliers:** `customers`, `suppliers` (`suppliers` is retained for internal expense/report persistence only; no Supplier REST API exists).
- **Products and inventory:** `products` (simplified in `V27` to `name`, `quantity`, `price`, `active`), `inventory_movements`, `invoice_line_items`.
- **Sales, receivables, and payments:** `sales`, `sale_items`, `sale_installment_schedules`, `accounts_receivable`, `cash_accounts`, `payments`, `payment_allocations`, `write_offs`.
- **Expenses and payables:** `expense_categories`, `expenses`, `accounts_payable`, `expense_attachments`.
- **Notifications and reminders:** `notification_preferences` (includes `last_inbound_whatsapp_at` and `whatsapp_opt_out_at` from `V30`), `reminder_rules`, `reminders`, `reminder_delivery_attempts`, `reminder_attachments` (`V28`).
- **Multi-tenant WhatsApp Cloud API (`V29`–`V30`):** `whatsapp_integrations`, `whatsapp_messages`, `whatsapp_media`, `whatsapp_message_statuses`, `whatsapp_webhook_events`, `whatsapp_templates`.
- **Fiscal:** `birds` (active `/api/v1/fiscal/birds` API); `fiscal_issuer_settings` (not exposed by application code).
- **Historical migration artifacts (not exposed by application code):** `negotiations`, `negotiation_interactions`, `negotiation_attachments`, `payroll_recipients`, `payroll_periods`, `payroll_statement_history`.
- **Dropped legacy tables (`V25`):** `users`, `roles`, `user_roles`, `accounts`.

File binaries for expense attachments, reminder attachments, and WhatsApp media are stored on private per-company filesystem paths (`<APP_ATTACHMENTS_STORAGE_DIR>/<companyId>/`), not as BLOBs in PostgreSQL.

## Migration history (`V1`–`V30`)

| Migrations | Purpose |
|---|---|
| `V1`–`V4` | Initial legacy auth/accounts/refresh tokens (auth tables later dropped in `V25`) |
| `V5`–`V7` | `companies` table, `audit_events`, and initial superuser seed foundations |
| `V8`–`V11` | `customers` (updated for `colaborador`/CPF/Google Drive email) and `suppliers` |
| `V12`–`V13`, `V17` | `products`, `inventory_movements`, `invoice_line_items`, and product code index (index dropped in `V27`) |
| `V14`–`V16` | `sales`, `sale_items`, `sale_installment_schedules`, `accounts_receivable`, `payments`, `payment_allocations`, `write_offs`, `expense_categories`, `expenses`, `accounts_payable`, `expense_attachments`, `cash_accounts` |
| `V18`–`V21` | Historical `negotiations*`, `notification_preferences`/`reminder_rules`/`reminders`/`reminder_delivery_attempts`, historical `payroll_*`, `fiscal_issuer_settings`, and `birds` |
| `V22` | Multi-company `companies` updates, `auth_accounts` (`SYSTEM_ADMINISTRATOR` & `COMPANY`), `refresh_tokens` and `audit_events` updates |
| `V23` | Cleared unscoped legacy rows and added `company_id NOT NULL REFERENCES companies(id)` across operational tables |
| `V24` | Composite tenant foreign keys `(company_id, <fk>)`, `UNIQUE (company_id, id)` parent keys, and company-scoped unique/query indexes |
| `V25` | Repointed remaining actor FKs to `auth_accounts(id)` and dropped `accounts`, `user_roles`, `roles`, `users` |
| `V26` | Local-dev-only `SYSTEM_ADMINISTRATOR` seed (`dev@financial.com`; startup in `production` profile refuses an active `dev@financial.com` via `SystemAdminBootstrapService.verifyProductionSafety()`) |
| `V27` | Simplified `products`: dropped 13 fiscal/classification columns (`kind`, `code`, `ncm`, `cst_csosn`, `cfop`, `unit`, `total_price`, `discount`, `icms_*`, `ipi_value`, `issqn_*`), renamed `description` → `name`, `quantity_on_hand` → `quantity`, `unit_price` → `price` |
| `V28` | Enhanced `reminders` (`customer_id`, `sale_id`, nullable `receivable_id`, `recipient_phone`, `message_content`, `sent_at`, expanded status checks) and added `reminder_attachments` |
| `V29`–`V30` | Created and hardened the 6 `whatsapp_*` tables (`whatsapp_integrations`, `whatsapp_messages`, `whatsapp_media`, `whatsapp_message_statuses`, `whatsapp_webhook_events`, `whatsapp_templates`) and added 24h window / opt-out columns on `notification_preferences` |

Database init, backup, systemd scheduling, and restore-drill scripts live in [`infrastructure/database`](../infrastructure/database/README.md). Production backups must be encrypted, tested, retained according to policy, and stored outside the primary database host. See [Operations Runbook](operations-runbook.md).
