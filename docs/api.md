# REST API Specification & Backend Scope

> Source of truth: [README.md](../README.md)

## 1. API Overview & Design Conventions

The backend is built as a **modular monolith** using **Java 25**, **Spring Boot**, **Spring Security + JWT**, **Jakarta Bean Validation**, and **OpenAPI / Swagger** for API documentation.

### Design Principles

- **DTO isolation:** Use DTOs for all API requests and responses; never expose JPA entities directly through REST endpoints.
- **Validation:** Enforce input constraints using Jakarta Bean Validation (`common/validation`).
- **Centralized error handling & responses:** Standardize error payloads and responses (`common/exception`, `common/response`).
- **Backend authority:** Financial calculations (subtotals, sale totals, outstanding balances) and derived statuses (installment and sale financial status) are computed by the backend, never trusted from clients.
- **Explicit business actions:** Sensitive financial and inventory operations use explicit action endpoints rather than generic `PUT`/`PATCH` CRUD updates.
- **Transactional boundaries:** Financial and inventory mutations execute within database transactions in service classes.

---

## 2. Authentication, Authorization & Security

### 2.1 Authentication

- **Mechanism:** Spring Security + JWT.
- **Password storage:** Secure password hashing; plaintext passwords are never stored.
- **Unified & role-aware authentication:**
  - Unified login (Company Account or System Administrator): `POST /api/auth/login` (resolves account type and returns `accountType` so clients route automatically to `/admin/companies` or `/dashboard`)
  - Dedicated System Administrator login (backward-compatible): `POST /api/admin/auth/login`
- **Token lifecycle:** Token expiration and secure role-scoped refresh strategy (`/api/auth/refresh` for `COMPANY_ACCOUNT`, `/api/admin/auth/refresh` for `SYSTEM_ADMIN`).
- **Account status enforcement:** Login and access must respect both `company_accounts.enabled` and `companies.status` (`ACTIVE` / `INACTIVE`).

### 2.2 Authorization & Tenant Context

| Actor | Access Scope |
|---|---|
| **System Administrator** | Platform-level operations (`/api/admin/**`) such as registering, updating, activating, and deactivating companies |
| **Company Account** | Business operations scoped strictly to its own company; cannot access platform administration |

**Tenant Identification Rule:**
- `company_id` must **always** be extracted from the authenticated security context (`TenantContext`, populated via `JwtAuthenticationFilter`), never from frontend-supplied `company_id` fields or parameters.
- Company ownership must be validated on every relevant operation.

### 2.3 Data Protection

- HTTPS for all production communication.
- Sensitive credentials encrypted or securely hashed as appropriate.
- Restricted access to personal information (e.g., customer CPF, WhatsApp, address, photo).
- Preserved audit trails for financial and inventory operations.
- Compliance with applicable LGPD requirements.

---

## 3. Endpoint Scope Overview

| Domain | Endpoint | Operation |
|---|---|---|
| Authentication | `POST /api/auth/login` | Unified login (Company Account & System Administrator) |
| Authentication | `POST /api/admin/auth/login` | Administrator-only login |
| Companies | `/api/admin/companies` | Company management |
| Customers | `/api/customers` | Customer CRUD |
| Products | `/api/products` | Product CRUD |
| Inventory | `/api/inventory/movements` | Stock history |
| Sales | `/api/sales` | Sales management |
| Installments | `/api/installments` | Installment queries |
| Payments | `/api/payments` | Payment management |
| Reminders | `/api/reminders` | Reminder management |
| Dashboard | `/api/dashboard` | Financial summaries |
| Settings | `/api/settings` | Company configuration |

---

## 4. Explicit Business Actions

Sensitive financial operations use explicit business action endpoints rather than generic CRUD mutations:

```http
POST /api/sales
POST /api/sales/{id}/confirm
POST /api/sales/{id}/cancel

POST /api/installments/{id}/payments

POST /api/reminders
POST /api/reminders/{id}/send

GET /api/customers/{id}/financial-history
GET /api/dashboard/financial-summary
```

---

## 5. Domain API Breakdown

### 5.1 Authentication (`/api/auth/login`, `/api/admin/auth/login`)
- **Actors:** Both Company Accounts and System Administrators via unified `POST /api/auth/login` (with `POST /api/admin/auth/login` retained for admin-only clients).
- **Behavior:** Authenticates credentials, enforces account/company activation status, returns `accountType` (`SYSTEM_ADMIN` or `COMPANY_ACCOUNT`) for client routing, and issues JWT credentials with token expiration and role-scoped refresh support (`/api/auth/refresh` and `/api/admin/auth/refresh`).

### 5.2 Companies (`/api/admin/companies`)
- **Actor:** System Administrator only.
- **Operations:** Register companies (with validated CPF/CNPJ `tax_identifier` and single `company_account`), update company information, activate/deactivate company accounts, and view registered companies.

### 5.3 Customers (`/api/customers`)
- **Actor:** Company Account.
- **Operations:** Register, update, search, and soft-delete customers; upload (`POST /api/customers/{id}/photo`), retrieve (`GET /api/customers/{id}/photo`), and delete (`DELETE /api/customers/{id}/photo`) customer profile photos (`JPG`, `JPEG`, `PNG`, `WEBP`, up to 500 KB); retrieve customer purchase history, financial information, outstanding balances, and payment history (`GET /api/customers/{id}/financial-history`).
- **Constraints:** CPF is mandatory, validated, and unique within the company; soft deletion preserves financial history; uploaded profile photos are validated by MIME type, extension, and magic bytes, and stored via `FileStorageService` (`app.storage.provider`).

### 5.4 Products (`/api/products`)
- **Actor:** Company Account.
- **Operations:** Register and update products, manage prices (`>= 0`), track available quantities (`>= 0`), and soft-delete catalog entries without affecting historical sales.

### 5.5 Inventory (`/api/inventory/movements`)
- **Actor:** Company Account.
- **Operations:** Query product stock movement history (`SALE`, `PURCHASE`, `ADJUSTMENT`, `RETURN`, `CANCELLATION`) showing `previous_quantity`, `quantity_change`, `new_quantity`, `reason`, and optional `sale_id`.

### 5.6 Sales (`/api/sales`)
- **Actor:** Company Account.
- **Operations:** Create sales with customer, products, discounts, and installment conditions (`POST /api/sales`, including optional fixed monthly `paymentDay` 1–28), confirm sales with transactional stock validation & deduction (`POST /api/sales/{id}/confirm`), cancel sales with stock restoration (`POST /api/sales/{id}/cancel`), explicitly recalculate open installment schedules (`PUT /api/sales/{id}/installment-schedule`), view sales history, and export Brazilian-formatted Sales Summary PDF reports for a single sale (`GET /api/sales/{id}/summary-pdf`) or filtered sales (`GET /api/sales/summary-pdf?customerId=&status=`).
- **Constraints:** Totals and subtotals are computed server-side; `sale_items` capture historical `product_name` and `unit_price` snapshots; PDF exports dynamically load the authenticated company header, customer details, items, installments/payments, and status breakdown strictly within the tenant scope.

### 5.7 Installments (`/api/installments`)
- **Actor:** Company Account.
- **Operations:** Query installments, filter upcoming, overdue, unpaid, or partially paid obligations, and update an individual installment's due date (`PUT /api/installments/{id}/due-date`) without altering sibling installments or payment history.
- **Derived state:** Exposes calculated `PENDING`, `PARTIALLY_PAID`, `PAID`, and `OVERDUE` status (including whether a `PARTIALLY_PAID` installment is also overdue) and outstanding balance (`amount - confirmed payments`).

### 5.8 Payments (`/api/payments` & `/api/installments/{id}/payments`)
- **Actor:** Company Account.
- **Operations:** Register full or partial payments against a specific installment (`POST /api/installments/{id}/payments`) with `payment_method` (`PIX`, `CASH`, `CREDIT_CARD`, `DEBIT_CARD`, `BANK_TRANSFER`, `OTHER`), `transaction_reference`, and `notes`; manage payment lifecycle (`CONFIRMED`, `CANCELLED`, `REFUNDED`).
- **Constraints:** Transactional locking prevents concurrent overpayment; cancelled payments are excluded from settled balances.

### 5.9 Reminders (`/api/reminders`) & WhatsApp Integration
- **Actor:** Company Account (and WhatsApp Cloud API webhooks).
- **System WhatsApp vs. Non-WhatsApp / External Reminders:**
  - `WHATSAPP` reminders are managed by the system's WhatsApp module, dispatched via `POST /api/reminders/{id}/send` or the background scheduler, and retried automatically on transient failures.
  - Non-WhatsApp / external reminders (`EXTERNAL`, `EMAIL`, `SMS`) operate outside the WhatsApp module: the scheduler never auto-dispatches them, `/send` rejects them, and manual delivery is recorded via `POST /api/reminders/{id}/mark-sent` (`MANUAL_EXTERNAL` delivery entry with optional notes).
- **Operations:** Create reminder drafts via JSON or multipart upload (`POST /api/reminders`), filter reminders by `status`, `customerId`, `installmentId`, `triggerType`, `channel`, or `externalOnly` (`GET /api/reminders`), upload (`POST /api/reminders/{id}/attachments`), download/view (`GET /api/reminders/{id}/attachments/{attachmentId}/content?download=`), and remove (`DELETE /api/reminders/{id}/attachments/{attachmentId}`) PDF/image attachments (`PDF`, `JPG`, `JPEG`, `PNG`, `WEBP`, up to 10 MB per file, max 5 files per reminder), dispatch WhatsApp reminders (`POST /api/reminders/{id}/send`), mark external reminders as sent (`POST /api/reminders/{id}/mark-sent`), and view reminder history and status (`PENDING`, `PROCESSING`, `SENT`, `DELIVERED`, `READ`, `FAILED`, `CANCELLED`).
- **Webhooks:** WhatsApp Cloud API webhook events update delivery statuses asynchronously when available.

### 5.10 Dashboard (`/api/dashboard`)
- **Actor:** Company Account.
- **Operations:** Retrieve financial summaries (`GET /api/dashboard/financial-summary`), total sales, total received payments, outstanding balances, overdue installments, monthly financial reports, and inventory reports.

### 5.11 Settings (`/api/settings`)
- **Actor:** Company Account.
- **Operations:** View and update company preferences in `company_settings`: `automatic_reminders_enabled`, `reminder_days_before`, `reminder_days_after`, `max_reminders_per_installment`, `minimum_reminder_interval_days`, `timezone`, and `default_reminder_channel` (`WHATSAPP`, `EXTERNAL`, `EMAIL`, `SMS`).

### 5.12 Bird Reservations (`/api/reservations`)
- **Actor:** Company Account (`COMPANY_ACCOUNT`).
- **Operations:**
  - `POST /api/reservations` — Create a reservation for a customer with 1+ products, agreed `totalAmount`, `reservationDate`, optional `expectedDeliveryDate`, and `notes`; allocates product stock.
  - `GET /api/reservations?customerId=&status=` — List reservations filtered by optional customer and/or `ReservationStatus` (`PENDING`, `PARTIALLY_PAID`, `FULLY_PAID`, `DELIVERED`, `CANCELLED`).
  - `GET /api/reservations/summary` — Aggregate counts by status and agreed/received/outstanding totals for the tenant.
  - `GET /api/reservations/{id}` — Retrieve full reservation details including items and payment history.
  - `PUT /api/reservations/{id}` — Update `expectedDeliveryDate`, `totalAmount` (cannot go below paid amount), or `notes` while not delivered or cancelled.
  - `POST /api/reservations/{id}/deliver` — Mark a `FULLY_PAID` reservation as `DELIVERED`.
  - `POST /api/reservations/{id}/cancel` — Cancel an undelivered reservation and restore allocated stock.
  - `POST /api/reservations/{id}/payments` — Record a flexible partial payment (`amount > 0` up to `outstandingBalance`) with variable date and `PaymentMethod`. Uses pessimistic locking to prevent concurrent overpayment.
  - `POST /api/reservations/{id}/payments/{paymentId}/cancel` — Cancel a confirmed payment and recompute status/balance.
  - `POST /api/reservations/{id}/payments/{paymentId}/refund` — Refund a confirmed payment and recompute status/balance.
  - `GET /api/reservations/{id}/pdf` — Export individual reservation report PDF with company identification, customer details, reserved items, payment history, and Brazilian formatting (`R$`, `dd/MM/yyyy`).

---

## 6. Backend Module & Package Architecture

```text
br.com.financial/
│
├── auth/
├── admin/
├── company/
├── customer/
├── product/
├── inventory/
├── sale/
├── installment/
├── payment/
├── reservation/
├── reminder/
├── storage/
├── whatsapp/
├── dashboard/
│
├── security/
│   ├── JwtAuthenticationFilter
│   ├── SecurityConfig
│   └── TenantContext
│
├── config/
│
├── common/
│   ├── exception/
│   ├── validation/
│   └── response/
│
└── FinancialApplication.java
```

Each business module follows a consistent internal layering:

```text
module/
├── controller/
├── service/
├── repository/
├── entity/
├── dto/
└── mapper/
```

---

## 7. API Testing Scope

Integration tests use **JUnit + PostgreSQL Testcontainers** and cover:

- Company registration and administrator flows
- Company and administrator authentication
- Customer and product CRUD
- Sale creation, confirmation, and automatic stock deduction
- Sale cancellation and stock restoration
- Payment registration and partial payment handling
- Reminder creation and sending
- Strict tenant isolation (e.g., Company A cannot access Company B records)
- Concurrency protection (no stock oversell on concurrent sales; no overpayment on concurrent installment payments)

---

## Related Documentation

- [Project Overview & Architecture (README.md)](../README.md)
- [Local Development & Developer Login](./DEVELOPMENT.md)
- [Database Architecture](./DATABASE.md)
- [Business Rules](./BUSINESS_RULES.md)
- [Development Roadmap](./ROADMAP.md)
