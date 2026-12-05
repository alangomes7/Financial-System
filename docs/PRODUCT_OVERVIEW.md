# Product Overview

## What the product is

Financial Management System is a centralized online management dashboard delivered as a multi-company modular monolith. Each company signs in to a shared hosted application and manages its own isolated operational and financial records. A platform-level System Administrator creates and administers company accounts.

The product centralizes small-business financial operations in one workspace: customer CRM records, simplified product catalog management, sales and installment schedules (including non-fiscal sale receipt PDFs), accounts receivable, expenses and accounts payable (with categories, recurring schedules, and file attachments), payment ledger and cash-account reconciliation, cash-flow summaries, payment reminders, tenant-scoped WhatsApp Cloud API messaging, and financial reports/exports. Official CLT payroll compliance (`folha`), internal payroll statements, customer negotiations, and standalone supplier management UI/REST CRUD are outside the active product scope.

## Audience and value proposition

The implemented audience is companies that need a single operational finance workspace and a platform operator responsible for onboarding and managing company accounts. The value proposition evidenced by the code is centralized browser access, structured financial workflows, company-scoped records, traceable payment operations with idempotency and reversals/refunds, non-fiscal sale PDF generation, direct WhatsApp delivery, CSV/XLSX/PDF exports, and reusable operational settings.

## SaaS business model

The architecture supports multiple companies in one hosted service, while the commercial billing layer is not yet implemented.

| Capability | Status | Evidence |
|---|---|---|
| Shared online dashboard for multiple companies | Implemented | `CompanyModel`, `company_id`-scoped entities, Next.js app |
| Company account activation/deactivation | Implemented | `is_active`, admin activate/deactivate/reset-password endpoints |
| Monthly/annual subscriptions | Planned | No subscription or plan entity/API found |
| Trial periods | Planned | No trial fields or workflow found |
| Payment gateway for SaaS billing | Planned | No billing provider integration found |
| Feature entitlements by plan | Planned | No plan/entitlement checks found |
| Automatic expiration/suspension for non-payment | Planned | Deactivation is administrator-driven |

Potential future plans can be commercialized around company size, transaction volume, enabled modules, attachment storage, and reporting limits, but those are product proposals rather than current behavior.

## How a company uses the platform

The current workflow is: the System Administrator signs in at `/admin/login`, creates a company and its `COMPANY` account in `/admin/companies` (which seeds default expense categories, cash accounts, and reminder rules); the company signs in at `/login`; the Next.js frontend calls `/api/v1` endpoints with a Bearer JWT; backend services resolve the authenticated `companyId` from the JWT principal; and operational records and uploaded media/attachments are stored isolated per company. There are no individual customer login accounts—customers are internal CRM records managed by each company.

```mermaid
flowchart LR
  A[System Administrator] -->|creates / activates| C[Company account]
  C -->|JWT login| W[Next.js dashboard]
  W -->|REST API| B[Spring Boot API]
  B -->|company-scoped queries| D[(PostgreSQL shared schema)]
  B -->|per-company storage| F[Attachments & Media]
  B -->|Cloud API v24.0| M[Meta WhatsApp Platform]
```
