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
| Companies | `/api/admin/companies`, `/api/company/me` | Company management & self-profile identification |
| Customers | `/api/customers` | Customer CRUD |
| Products | `/api/products` | Product CRUD |
| Inventory | `/api/inventory/movements` | Stock history |
| Sales | `/api/sales` | Sales management |
| Installments | `/api/installments` | Installment queries |
| Payments | `/api/payments` | Payment management |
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

GET /api/customers/{id}/financial-history
GET /api/dashboard/financial-summary
```

---

## 5. Domain API Breakdown

### 5.1 Authentication (`/api/auth/login`, `/api/admin/auth/login`)
- **Actors:** Both Company Accounts and System Administrators via unified `POST /api/auth/login` (with `POST /api/admin/auth/login` retained for admin-only clients).
- **Behavior:** Authenticates credentials, enforces account/company activation status, returns `accountType` (`SYSTEM_ADMIN` or `COMPANY_ACCOUNT`) for client routing, and issues JWT credentials with token expiration and role-scoped refresh support (`/api/auth/refresh` and `/api/admin/auth/refresh`).

### 5.2 Companies (`/api/admin/companies`, `/api/company/me`)
- **Actors:** System Administrator (`/api/admin/companies`) and authenticated Company Account (`/api/company/me*`).
- **Admin Operations:** Register and update companies (`cnpj`, `cpf`, optional `ctfNumber`, `tax_identifier`, email, phone/WhatsApp, address) and activate/deactivate company accounts.
- **Company Self-Service Operations (strictly tenant-isolated via JWT `TenantContext`):**
  - `GET /api/company/me` & `PUT /api/company/me` — View and update the authenticated company's own profile (`name`, `cnpj`, `cpf`, optional `ctfNumber`, `email`, optional `phone`, optional `address`). Validates CNPJ/CPF check digits, email, optional CTF format (4–20 digits), optional phone/WhatsApp format (10–15 digits), postal code (8 digits), and state (2 letters). Spoofed headers/query parameters cannot target another tenant.
  - `PUT /api/company/me/branding` — Update the authenticated company's PDF brand color palette (`#RRGGBB` primary, secondary, and accent colors; blank/null resets to defaults).
  - `POST /api/company/me/logo`, `GET /api/company/me/logo`, `DELETE /api/company/me/logo` — Upload/replace, download, or remove the authenticated company's transparent PNG logo (up to 2 MB; strictly validates PNG format and alpha transparency).
- **Authorization Rules:** A company account cannot view or modify another company's profile or call `/api/admin/companies/**` (`403 Forbidden`). System Administrators retain full `/api/admin/companies` management and receive `403 Forbidden` on tenant-scoped `/api/company/me*` endpoints.
- **PDF Header Identification Rules:** Every generated PDF header (`GET /api/sales/{id}/summary-pdf`, `GET /api/sales/summary-pdf`, `GET /api/reservations/{id}/pdf`) renders `CNPJ` with strict priority over `CPF` (never both simultaneously, omitted cleanly if neither is present), plus formatted optional `CTF: <number>` alongside contact info, address, transparent PNG logo, and brand palette when present and valid. All future PDF exports reflect profile/branding updates automatically.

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
- **Operations:** Create sales with customer, products, discounts, and installment conditions (`POST /api/sales`, including optional fixed monthly `paymentDay` 1–28; each sale receives a per-company sequential `saleNumber` starting at 1), confirm sales with transactional stock validation & deduction (`POST /api/sales/{id}/confirm`), cancel sales with stock restoration (`POST /api/sales/{id}/cancel`), explicitly recalculate open installment schedules (`PUT /api/sales/{id}/installment-schedule`), view sales history, and export Brazilian-formatted Sales Summary PDF reports for a single sale (`GET /api/sales/{id}/summary-pdf`) or filtered sales (`GET /api/sales/summary-pdf?customerId=&status=`).
- **Constraints:** Totals and subtotals are computed server-side; `sale_items` capture historical `product_name` and `unit_price` snapshots; PDF exports dynamically load the authenticated company header, customer details, items, installments/payments, and status breakdown strictly within the tenant scope.

### 5.7 Installments (`/api/installments`)
- **Actor:** Company Account.
- **Operations:** Query installments, filter upcoming, overdue, unpaid, or partially paid obligations, and update an individual installment's due date (`PUT /api/installments/{id}/due-date`) without altering sibling installments or payment history.
- **Derived state:** Exposes calculated `PENDING`, `PARTIALLY_PAID`, `PAID`, and `OVERDUE` status (including whether a `PARTIALLY_PAID` installment is also overdue) and outstanding balance (`amount - confirmed payments`).

### 5.8 Payments (`/api/payments` & `/api/installments/{id}/payments`)
- **Actor:** Company Account.
- **Operations:** Register full or partial payments against a specific installment (`POST /api/installments/{id}/payments`) with `payment_method` (`PIX`, `CASH`, `CREDIT_CARD`, `DEBIT_CARD`, `BANK_TRANSFER`, `OTHER`), `transaction_reference`, and `notes`; permanently delete incorrect payment entries (`DELETE /api/payments/{id}`) to recalculate balances and statuses without recording a cancellation; manage genuine cancellations/refunds (`CONFIRMED`, `CANCELLED`, `REFUNDED`). Payment responses expose per-sale sequential `paymentNumber` / `expectedPayments` (`N/M`) alongside `installmentNumber` / `totalInstallments`.
- **Constraints:** Transactional locking prevents concurrent overpayment; cancelled payments are excluded from settled balances.

### 5.9 WhatsApp Sharing (Client-Side Click to Chat)
- The Reminders module and WhatsApp Cloud API / Meta webhooks have been completely removed.
- All WhatsApp sharing is performed exclusively in the frontend via official `https://wa.me/<phone>?text=<encoded>` Click to Chat links (`frontend/src/lib/whatsapp-share.ts` and `PdfShareActions.tsx`), with no Meta API credentials or server-side messaging.
- Users generate/download the PDF locally first, then manually attach, preview, and explicitly send it in WhatsApp.

### 5.10 Dashboard (`/api/dashboard`)
- **Actor:** Company Account.
- **Operations:** Retrieve financial summaries (`GET /api/dashboard/financial-summary`), total sales, total received payments, outstanding balances, overdue installments, monthly financial reports, and inventory reports.

### 5.11 Settings & Branding (`/api/settings`)
- **Actor:** Company Account.
- **Operations:**
  - `GET /api/settings` & `PUT /api/settings` — View and update company preferences in `company_settings`: `timezone` plus current branding metadata (`hasLogo`, `logoUrl`, `brandPrimaryColor`, `brandSecondaryColor`, `brandAccentColor`).
  - `PUT /api/settings/branding` — Configure the company's PDF brand color palette (`#RRGGBB` primary, secondary, and accent colors; blank/null resets to system defaults). Applied across all Sales Summary and Reservation PDFs with automatic WCAG text contrast and fallback layout.
  - `POST /api/settings/branding/logo` — Upload the company's transparent PNG logo (up to 2 MB; strictly validates PNG format and alpha channel transparency with non-opaque background pixels).
  - `GET /api/settings/branding/logo` & `DELETE /api/settings/branding/logo` — Download or remove the tenant's logo.

### 5.12 Bird Reservations (`/api/reservations`)
- **Actor:** Company Account (`COMPANY_ACCOUNT`).
- **Operations:**
  - `POST /api/reservations` — Create a reservation for a customer with 1+ products, agreed `totalAmount`, `reservationDate`, optional `expectedDeliveryDate`, `notes`, and optional installment schedule (`installmentCount`, `firstDueDate`, `paymentDay` 1–28); assigns a per-company sequential `reservationNumber` starting at 1 and allocates product stock.
  - `GET /api/reservations?customerId=&status=` — List reservations filtered by optional customer and/or `ReservationStatus` (`PENDING`, `PARTIALLY_PAID`, `FULLY_PAID`, `DELIVERED`, `CANCELLED`).
  - `GET /api/reservations/summary` — Aggregate counts by status and agreed/received/outstanding totals for the tenant.
  - `GET /api/reservations/payments?reservationId=&status=&paymentMethod=` — List reservation payments across the tenant (or for a specific reservation) with independent per-reservation `paymentNumber` / `expectedPayments` (`N/M`) sequence fields.
  - `GET /api/reservations/{id}` — Retrieve full reservation details including items, sequential installments (`installments`), and payment history.
  - `PUT /api/reservations/{id}` — Update `expectedDeliveryDate`, `totalAmount` (cannot go below paid amount), or `notes` while not delivered or cancelled.
  - `POST /api/reservations/{id}/installments` — Append a new sequential installment (`amount`, optional `dueDate`) to an open reservation, updating `totalAmount` and recomputing status.
  - `POST /api/reservations/{id}/deliver` — Mark a `FULLY_PAID` reservation as `DELIVERED`.
  - `POST /api/reservations/{id}/cancel` — Cancel an undelivered reservation and restore allocated stock.
  - `POST /api/reservations/{id}/payments` — Record a full, partial, or multi-installment payment (`amount > 0`, never exceeding total `outstandingBalance`). Supports explicit `allocationStrategy` (`PROGRESSIVE` or `REGRESSIVE`) when payment exceeds the current installment balance, and `remainingBalanceStrategy` (`KEEP_ON_INSTALLMENT`, `NEXT_INSTALLMENT`, or `FINAL_INSTALLMENTS`) for partial payments. Returns `allocations` (`installmentId`, `installmentNumber`, `allocatedAmount`, `allocationOrder`) and preserves full payment history. Uses pessimistic locking plus optimistic `@Version` locking on the reservation row to prevent concurrent overpayment. Customer credit balances have been completely removed (`/api/reconciliation/**` endpoints no longer exist).
  - `POST /api/reservations/{id}/payments/{paymentId}/cancel` — Cancel a confirmed payment and recompute status/balance.
  - `POST /api/reservations/{id}/payments/{paymentId}/refund` — Refund a confirmed payment and recompute status/balance.
  - `DELETE /api/reservations/{id}/payments/{paymentId}` — Permanently delete an incorrect reservation payment record without registering a cancellation, and recompute paid total/balance/status.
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
