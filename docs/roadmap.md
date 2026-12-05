# Roadmap

## Current scope

The application currently implements a multi-company financial operations platform (`SYSTEM_ADMINISTRATOR` + `COMPANY` accounts) covering:

- Platform company account provisioning and lifecycle management (`/admin/companies`).
- Financial overview dashboard (`/`), company settings (`/settings`), and customer CRM (`/customers`).
- Simplified product catalog (`/products`, with backend movement and invoice-line APIs).
- Sales, installment schedule adjustments, non-fiscal receipt PDFs (`/sales`, `/sales/[id]/documento`), and accounts receivable (`/receivables`).
- Expenses, categories, recurring expenses, private file attachments (`/expenses`), and accounts payable (`/payables`).
- Cash accounts, payment ledger with idempotency, reversals, refunds, cash-flow summaries, and balance reconciliation (`/payments`).
- Payment reminders (`/reminders`), multi-tenant Meta WhatsApp Cloud API integration (`/dashboard/settings/integrations/whatsapp`), and PDF/XLSX/CSV report exports (`/reports`).
- Backend-only bird registry API (`/api/v1/fiscal/birds`).

Official CLT payroll (`folha`), internal payroll statements, customer negotiations, and standalone supplier UI/REST CRUD are outside active scope and have been removed from the application.

## Future SaaS priorities

1. Subscription plans, billing, payment gateway integration, trials, and entitlement enforcement.
2. Stronger tenant-isolation defense in depth (e.g., PostgreSQL RLS) and expanded cross-company automated tests.
3. Durable object storage for attachments/media, centralized monitoring, alerting, encrypted backups, and disaster recovery automation.
4. Production container images (Dockerfiles), infrastructure-as-code, scaling, and high-availability controls.
