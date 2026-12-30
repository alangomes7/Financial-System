# Database Architecture

> Source of truth: [README.md](../README.md)

## 1. Overview & Architectural Principles

The **Financial System** uses **PostgreSQL** with **Spring Data JPA / Hibernate** for ORM and **Flyway** for incremental schema evolution.

The database follows a **shared-database, shared-schema multi-tenant architecture**: all companies share the same PostgreSQL database and schema, while business records are logically isolated per tenant.

**Core modeling principle:**

> A sale is not a payment. An installment is not a payment. A stock quantity is not a stock movement. A reminder is not a payment status.

These concepts must remain separate tables in the database to preserve financial integrity, auditability, historical accuracy, and future extensibility. The database is the foundation of the application and must be finalized before implementing frontend functionality or extensive REST controllers.

---

## 2. Main Tables

| Table | Responsibility |
|---|---|
| `system_admins` | Platform administrator accounts |
| `companies` | Registered companies (tenants) |
| `company_accounts` | Company authentication |
| `customers` | Customer records |
| `products` | Product catalog |
| `stock_movements` | Inventory history |
| `sales` | Sales transactions |
| `sale_items` | Products included in sales |
| `installments` | Payment obligations |
| `payments` | Payments received |
| `reminders` | Reminder history |
| `reminder_attachments` | Reminder files |
| `company_settings` | Company preferences |

---

## 3. Entity Relationships

```text
COMPANIES
    │
    ├── COMPANY_ACCOUNTS
    ├── CUSTOMERS
    ├── PRODUCTS
    ├── SALES
    ├── STOCK_MOVEMENTS
    └── COMPANY_SETTINGS

CUSTOMERS
    │
    └── SALES
          │
          ├── SALE_ITEMS
          │     │
          │     └── PRODUCTS
          │
          └── INSTALLMENTS
                │
                ├── PAYMENTS
                │
                └── REMINDERS
                       │
                       └── REMINDER_ATTACHMENTS
```

---

## 4. Table Specifications

### 4.1 `system_admins`

Stores platform-level administrator accounts responsible for managing registered companies on the platform (created in migration `V1`).

- **Primary Key:** `id` (`UUID`) per global database design rules.
- **Note:** Detailed column definitions are finalized during the V1 Flyway schema design, adhering to the rules in [Section 5](#5-database-design-rules) (UUID primary keys, `TIMESTAMPTZ` timestamps, and secure password hashing without plaintext storage).

### 4.2 `companies`

Companies are the tenants of the application. Managed by the System Administrator.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Internal primary key |
| `tax_identifier` | `VARCHAR(14)` | CPF or CNPJ |
| `name` | `VARCHAR(150)` | Company name |
| `email` | `VARCHAR(150)` | Contact email |
| `phone` | `VARCHAR(20)` | Contact phone |
| `address` | Structured fields | Company address |
| `status` | `VARCHAR(20)` | `ACTIVE` / `INACTIVE` |
| `created_at` | `TIMESTAMPTZ` | Registration date |
| `updated_at` | `TIMESTAMPTZ` | Last update |

**Rules & Constraints:**
- Internal `UUID` (`id`) is the primary key.
- `tax_identifier` (CPF or CNPJ) must be stored as a string and validated before registration.

### 4.3 `company_accounts`

Each registered company has exactly one login account in the initial version.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `company_id` | `UUID` | Owner company (`UNIQUE`) |
| `email` | `VARCHAR(150)` | Account login email (globally `UNIQUE`) |
| `password_hash` | `VARCHAR(255)` | Securely hashed password |
| `enabled` | `BOOLEAN` | Account enabled flag |
| `last_login_at` | `TIMESTAMPTZ` | Last login timestamp |
| `created_at` | `TIMESTAMPTZ` | Creation date |
| `updated_at` | `TIMESTAMPTZ` | Last update |

**Constraints:**
- `company_id` must be unique (1:1 with `companies`).
- `email` must be globally unique.
- Passwords must be securely hashed (never stored in plaintext).
- Account access must respect the associated company's activation status (`ACTIVE` / `INACTIVE`).

### 4.4 `customers`

Each company maintains its own customer database.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `company_id` | `UUID` | Owner company |
| `cpf` | `VARCHAR(11)` | Customer CPF |
| `name` | `VARCHAR(150)` | Customer name |
| `photo` | `VARCHAR(500)` | Customer photo URL or `/api/customers/{id}/photo` path |
| `photo_storage_key` | `VARCHAR(500)` | Storage key for uploaded customer profile photo |
| `photo_content_type` | `VARCHAR(100)` | MIME type of uploaded profile photo (`image/jpeg`, `image/png`, `image/webp`) |
| `whatsapp` | `VARCHAR(20)` | WhatsApp number |
| `postal_code` | `VARCHAR(8)` | CEP |
| `street` | `VARCHAR(150)` | Street |
| `number` | `VARCHAR(20)` | Address number |
| `complement` | `VARCHAR(100)` | Additional information |
| `neighborhood` | `VARCHAR(100)` | Neighborhood |
| `city` | `VARCHAR(100)` | City |
| `state` | `VARCHAR(2)` | State |
| `created_at` | `TIMESTAMPTZ` | Registration date |
| `updated_at` | `TIMESTAMPTZ` | Last update |
| `deleted_at` | `TIMESTAMPTZ` | Soft deletion |

**Constraints & Rules:**
- Belongs to one company (`company_id`).
- `cpf` is not optional, must be validated, and must be unique within the company when provided.
- Composite uniqueness `(company_id, id)` supports tenant-safe foreign keys from `sales`.
- Soft-deleted via `deleted_at` so customer deletion never removes financial history.

### 4.5 `products`

Each company manages its own product catalog.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `company_id` | `UUID` | Owner company |
| `name` | `VARCHAR(150)` | Product name |
| `quantity` | `INTEGER` | Available stock |
| `price` | `NUMERIC(12,2)` | Current unit price |
| `created_at` | `TIMESTAMPTZ` | Registration date |
| `updated_at` | `TIMESTAMPTZ` | Last update |
| `deleted_at` | `TIMESTAMPTZ` | Soft deletion |

**Constraints & Rules:**
- `quantity` cannot be negative (`>= 0`).
- `price` cannot be negative (`>= 0`).
- Soft-deleted via `deleted_at` so historical `sale_items` remain intact.

### 4.6 `stock_movements`

Maintains the immutable audit trail of all inventory changes.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `company_id` | `UUID` | Owner company |
| `product_id` | `UUID` | Associated product |
| `sale_id` | `UUID` | Related sale, nullable |
| `movement_type` | `VARCHAR(30)` | Movement classification |
| `quantity_change` | `INTEGER` | Positive or negative change |
| `previous_quantity` | `INTEGER` | Previous stock |
| `new_quantity` | `INTEGER` | Resulting stock |
| `reason` | `VARCHAR(255)` | Movement explanation |
| `created_at` | `TIMESTAMPTZ` | Movement date |

**Supported `movement_type` values:**
- `SALE`
- `PURCHASE`
- `ADJUSTMENT`
- `RETURN`
- `CANCELLATION`

### 4.7 `sales`

Represents commercial transactions between a company and its customers.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `company_id` | `UUID` | Owner company |
| `customer_id` | `UUID` | Associated customer |
| `sale_date` | `TIMESTAMPTZ` | Sale date |
| `total_amount` | `NUMERIC(12,2)` | Sale total |
| `discount_amount` | `NUMERIC(12,2)` | Discount |
| `notes` | `TEXT` | Additional information |
| `status` | `VARCHAR(20)` | Financial/business status |
| `created_at` | `TIMESTAMPTZ` | Creation date |
| `updated_at` | `TIMESTAMPTZ` | Last update |
| `cancelled_at` | `TIMESTAMPTZ` | Cancellation date |

**Rules:**
- Cancelled sales retain their historical records (`cancelled_at`).
- Composite foreign key `(company_id, customer_id)` enforces that the customer belongs to the same company.

### 4.8 `sale_items`

Line items belonging to a sale. Stores historical snapshots so later product updates do not alter past sales.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `company_id` | `UUID` | Owner company |
| `sale_id` | `UUID` | Associated sale |
| `product_id` | `UUID` | Associated product |
| `product_name` | `VARCHAR(150)` | Historical name snapshot |
| `quantity` | `INTEGER` | Quantity sold |
| `unit_price` | `NUMERIC(12,2)` | Historical unit price snapshot |
| `subtotal` | `NUMERIC(12,2)` | `quantity × unit_price` |

### 4.9 `installments`

Represents financial payment obligations generated by a sale.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `company_id` | `UUID` | Owner company |
| `sale_id` | `UUID` | Associated sale |
| `installment_number` | `INTEGER` | Installment sequence |
| `amount` | `NUMERIC(12,2)` | Original installment value |
| `due_date` | `DATE` | Payment deadline |
| `created_at` | `TIMESTAMPTZ` | Creation date |
| `updated_at` | `TIMESTAMPTZ` | Last update |

**Constraints:**
- `UNIQUE (sale_id, installment_number)`
- Status (`PENDING`, `PARTIALLY_PAID`, `PAID`, `OVERDUE`) is calculated from `amount`, confirmed `payments`, and `due_date` rather than stored independently of payment records.

### 4.10 `payments`

Represents actual money received from customers against an installment.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `company_id` | `UUID` | Owner company |
| `installment_id` | `UUID` | Associated installment |
| `amount` | `NUMERIC(12,2)` | Received amount |
| `payment_method` | `VARCHAR(30)` | Payment method |
| `payment_date` | `TIMESTAMPTZ` | Payment date |
| `status` | `VARCHAR(20)` | Payment status |
| `transaction_reference` | `VARCHAR(150)` | External reference |
| `notes` | `TEXT` | Additional information |
| `created_at` | `TIMESTAMPTZ` | Registration date |

**Supported `payment_method` values:**
- `PIX`
- `CASH`
- `CREDIT_CARD`
- `DEBIT_CARD`
- `BANK_TRANSFER`
- `OTHER`

**Supported `status` values:**
- `CONFIRMED` (only confirmed payments contribute to the settled balance)
- `CANCELLED`
- `REFUNDED`

### 4.11 `reminders`

Tracks manual and automatic customer notifications per installment.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `company_id` | `UUID` | Owner company |
| `installment_id` | `UUID` | Associated installment |
| `channel` | `VARCHAR(20)` | `WHATSAPP` |
| `trigger_type` | `VARCHAR(20)` | `MANUAL` / `AUTOMATIC` |
| `status` | `VARCHAR(20)` | Sending status |
| `message` | `TEXT` | Message content |
| `scheduled_at` | `TIMESTAMPTZ` | Scheduled time |
| `sent_at` | `TIMESTAMPTZ` | Actual sending time |
| `external_message_id` | `VARCHAR(150)` | WhatsApp message ID |
| `error_message` | `TEXT` | Sending error |
| `created_at` | `TIMESTAMPTZ` | Creation date |

**Supported `status` values:**
- `SCHEDULED`
- `PENDING`
- `PROCESSING`
- `SENT`
- `FAILED`
- `CANCELLED`

### 4.12 `reminder_attachments`

Stores metadata for files attached to reminders.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `reminder_id` | `UUID` | Associated reminder |
| `file_name` | `VARCHAR(255)` | Original file name |
| `file_url` | `TEXT` | Relative API download path or external object URL |
| `storage_key` | `VARCHAR(500)` | Storage key for uploaded attachment file |
| `file_type` | `VARCHAR(100)` | MIME / file type |
| `file_size` | `BIGINT` | File size in bytes |
| `created_at` | `TIMESTAMPTZ` | Creation date |

**Storage rule:** Binary files (PDF documents or images) must be stored via the `FileStorageService` abstraction (persistent local filesystem or future cloud object storage) rather than directly inside PostgreSQL.

### 4.13 `company_settings`

Stores per-company reminder behavior and business preferences.

| Attribute | Type | Description |
|---|---|---|
| `id` | `UUID` | Primary key |
| `company_id` | `UUID` | Owner company |
| `automatic_reminders_enabled` | `BOOLEAN` | Enable/disable automatic reminders |
| `reminder_days_before` | `INTEGER` | Days before due date to remind |
| `reminder_days_after` | `INTEGER` | Days after due date to remind |
| `max_reminders_per_installment` | `INTEGER` | Cap on reminders per installment |
| `minimum_reminder_interval_days` | `INTEGER` | Minimum interval between reminders |
| `created_at` | `TIMESTAMPTZ` | Creation date |
| `updated_at` | `TIMESTAMPTZ` | Last update |

---

## 5. Database Design Rules

1. Use `UUID` as the primary key for application entities.
2. Use `NUMERIC(12,2)` for all monetary values.
3. Use `TIMESTAMPTZ` for all timestamps.
4. Use `DATE` for installment due dates.
5. Use foreign keys to maintain referential integrity.
6. Use composite foreign keys to enforce tenant ownership across related tables.
7. Use indexes on frequently queried columns.
8. Use database transactions for all financial and inventory operations.
9. Avoid physical deletion of financial records; use soft deletion (`deleted_at`), cancellation (`cancelled_at`), or reversal/refund statuses instead.

---

## 6. Multi-Tenant Isolation & Concurrency

### 6.1 Tenant Isolation via Composite Foreign Keys

Every company-owned entity must include a `company_id` referencing its owning company. Composite foreign keys prevent records from referencing entities that belong to another tenant:

```sql
ALTER TABLE customers
ADD CONSTRAINT uq_customer_company
UNIQUE (company_id, id);

ALTER TABLE sales
ADD CONSTRAINT fk_sale_customer_company
FOREIGN KEY (company_id, customer_id)
REFERENCES customers(company_id, id);
```

PostgreSQL Row-Level Security (RLS) can be implemented as an additional defense-in-depth layer.

### 6.2 Transactional Locking & Concurrency

- **Inventory updates:** Stock checks, deductions on sale confirmation, `stock_movements` inserts, and stock restoration on cancellation must execute atomically in a single transaction so concurrent sales cannot oversell the same product stock.
- **Payment registration:** The backend must lock or safely serialize access to the target installment before computing the outstanding balance, validating the payment amount, inserting the payment, and committing—preventing concurrent requests from overpaying the same installment.
- **Automatic reminders:** Reminder scheduling and execution must be idempotent so duplicate scheduler runs do not create duplicate automatic reminders.

---

## 7. Database Migration Strategy (Flyway)

Flyway manages schema evolution via incremental, versioned SQL scripts in `src/main/resources/db/migration/`:

| Migration | Script | Description |
|---|---|---|
| `V1` | `V1__create_system_admins_and_companies.sql` | System administrators and companies |
| `V2` | `V2__create_company_accounts.sql` | Company accounts |
| `V3` | `V3__create_customers.sql` | Customers |
| `V4` | `V4__create_products.sql` | Products |
| `V5` | `V5__create_sales_and_sale_items.sql` | Sales and sale items |
| `V6` | `V6__create_installments.sql` | Installments |
| `V7` | `V7__create_payments.sql` | Payments |
| `V8` | `V8__create_stock_movements.sql` | Stock movements |
| `V9` | `V9__create_reminders.sql` | Reminders |
| `V10` | `V10__create_reminder_attachments.sql` | Reminder attachments |
| `V11` | `V11__create_company_settings.sql` | Company settings |
| `V12` | `V12__create_whatsapp_integrations_and_webhooks.sql` | WhatsApp integration and webhook events |
| `V13` | `V13__support_external_reminders.sql` | External reminder channels |
| `V14` | `V14__add_file_storage_metadata.sql` | Storage keys & content types for customer photos and reminder attachments |
| `V15` | `V15__create_reservations.sql` | Bird reservations (`reservations`, `reservation_items`, `reservation_payments`) |
| `V16` | `V16__add_sale_payment_day.sql` | Persist configurable monthly `payment_day` (1–28) on `sales` |
| `V17` | `V17__add_transaction_and_reservation_installment_numbering.sql` | Per-company `sale_number` and `reservation_number` sequences, `reservation_installments`, and installment references on `reservation_payments` |
| `V18` | `V18__add_company_branding.sql` | Per-company transparent PNG logo storage metadata and brand color palette (`brand_primary_color`, `brand_secondary_color`, `brand_accent_color`) on `company_settings` |
| `V19` | `V19__add_company_identification_fields.sql` | Dedicated optional `cnpj`, `cpf`, and `ctf_number` columns on `companies` with backfill from `tax_identifier` |
| `V32` (PG) / `V19` (SQLite) | `V32__payment_allocations_and_remove_customer_credits.sql` / `V19__payment_allocations_and_remove_customer_credits.sql` | Adds `reservations.version` (`@Version`), `uq_reservation_payments_company_and_id`, `reservation_payments.allocation_strategy` (`PROGRESSIVE` / `REGRESSIVE`) and `remaining_balance_strategy` (`KEEP_ON_INSTALLMENT` / `NEXT_INSTALLMENT` / `FINAL_INSTALLMENTS`); creates `payment_allocations` (with backfill of existing installment-linked payments) and `installment_balance_adjustments`; drops legacy `customer_credit_applications`, `customer_credits`, `customer_debits`, and `payment_reconciliation_adjustments` tables |

**Migration rule:** Migrations must be incremental and must never silently modify historical financial data.

---

## 8. Database-First Foundation Checklist

Before implementing frontend functionality or extensive REST controllers, complete:

1. Finalize the Entity Relationship Diagram.
2. Define all database tables.
3. Define primary and foreign keys.
4. Define composite tenant constraints.
5. Define indexes and unique constraints.
6. Implement Flyway migrations.
7. Map entities using JPA.
8. Test the database relationships (using **JUnit + PostgreSQL Testcontainers**).
9. Implement tenant isolation.
10. Implement transactional financial operations.

---

## Related Documentation

- [Project Overview & Architecture (README.md)](../README.md)
- [Business Rules](./BUSINESS_RULES.md)
- [REST API Specification](./API.md)
- [Development Roadmap](./ROADMAP.md)
