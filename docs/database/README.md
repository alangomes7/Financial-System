# Database Architecture & Operations

The **Financial System** uses a **dual-engine persistence architecture** built on **Spring Boot 4.1.3 (Java 25)**, **Spring Data JPA / Hibernate** (`ddl-auto: validate`), and **Flyway** (`validate-on-migrate: true`):

| Mode | Engine | Migrations Path | Current Schema | Configuration |
| --- | --- | --- | --- | --- |
| **SaaS / Server & Local Dev** | **PostgreSQL 17** (`postgres:17-alpine3.25` via [`Dockerfile.postgres`](../../Dockerfile.postgres) & [`docker-compose.yml`](../../docker-compose.yml)) | [`backend/src/main/resources/db/migration/postgresql/`](../../backend/src/main/resources/db/migration/postgresql/) | `V1`–`V35` | [`application.yml`](../../backend/src/main/resources/application.yml) |
| **Desktop (`desktop` profile)** | **SQLite** (`sqlite-jdbc` `3.49.1.0` + `SQLiteDialect`) | [`backend/src/main/resources/db/migration/sqlite/`](../../backend/src/main/resources/db/migration/sqlite/) | `V1`–`V22` | [`application-desktop.yml`](../../backend/src/main/resources/application-desktop.yml) |

Both engines share the same **16 active JPA-mapped tables** and enforce identical domain constraints, tenant isolation rules, and financial invariants.

> **Core modeling principle:** A reservation/sale is not a payment. An installment is not a payment. A stock quantity is not a stock movement. Keeping these concepts separate preserves financial integrity, auditability, and historical accuracy.

---

## 1. Core Modeling & Multi-Tenant Principles

### 1.1 Shared-Database, Shared-Schema Multi-Tenancy

All companies share the same database and schema, while business records are logically isolated by tenant:

- Every tenant-owned table includes a non-nullable `company_id` referencing `companies(id)`.
- Parent tables declare `UNIQUE (company_id, id)`.
- Child tables enforce **composite tenant foreign keys** referencing `(company_id, <parent_id>)`, making cross-tenant references impossible at the database layer.
- Default delete semantics:
  - `ON DELETE RESTRICT` for core financial and historical entities (`companies`, `customers`, `products`, `reservations`, `reservation_installments`).
  - `ON DELETE CASCADE` for tightly owned child artifacts (`reservation_items`, `reservation_status_history`, `payment_allocations`, `installment_balance_adjustments`, `company_pdf_settings`, `company_pdf_assets`).

### 1.2 Unified Reservation / Salle Lifecycle

Since PostgreSQL `V23` / SQLite `V11`, sales ("Salles") and reservations share a single aggregate (`reservations`):

- **Lifecycle statuses:** `PENDING` → `CONFIRMED` → `SALLE` (or `CANCELLED`). The obsolete `COMPLETED` status was migrated to `SALLE` and removed in PG `V28`–`V29` / SQLite `V16`.
- **Origin:** `RESERVATION` or `SALLE` tracks how the record started.
- **Payment progress** is decoupled from the lifecycle status and derived from `reservation_installments`, `reservation_payments`, and `payment_allocations`.

### 1.3 Data Type, Precision & Integrity Standards

| Concern | PostgreSQL | SQLite | Notes |
| --- | --- | --- | --- |
| Primary keys | `UUID` | `VARCHAR(36)` | Mapped via `hibernate.type.preferred_uuid_jdbc_type: VARCHAR` on SQLite |
| Monetary amounts | `NUMERIC(12, 2)` | `NUMERIC(12, 2)` | Non-negative/positive `CHECK` constraints enforced per column |
| Timestamps (instants) | `TIMESTAMPTZ` | `TIMESTAMP` | Hibernate stores JDBC instants in `UTC`; DB default business timezone is `America/Sao_Paulo` |
| Calendar dates | `DATE` | `DATE` | Used for `expected_delivery_date` and installment `due_date` |
| Booleans | `BOOLEAN` (`TRUE`/`FALSE`) | `BOOLEAN` (`1`/`0`) | Used in partial unique indexes and flags |
| Soft deletion | `deleted_at TIMESTAMPTZ` | `deleted_at TIMESTAMP` | Applied on `customers` and `products` to protect historical references |
| Optimistic locking | `reservations.version BIGINT` | `reservations.version BIGINT` | JPA `@Version`, default `0` |
| Request idempotency | `reservations.client_request_id` | `reservations.client_request_id` | Partial unique index per `(company_id, client_request_id)` |
| Single down payment | Partial unique index | Partial unique index | At most one `CONFIRMED` `down_payment` per `(company_id, reservation_id)` |
| External files | `*_storage_key`, `*_content_type` | `*_storage_key`, `*_content_type` | Binary assets stored on disk via `app.storage.*`, not as DB BLOBs |

---

## 2. Entity Relationship Diagram

```mermaid
erDiagram
    system_admins {
        uuid id PK
        varchar email UK
    }

    companies ||--o| company_accounts : "1:1 login"
    companies ||--o| company_settings : "1:1 settings"
    companies ||--o| company_pdf_settings : "1:1 PDF layout"
    companies ||--o{ company_pdf_assets : "owns"
    companies ||--o{ customers : "owns"
    companies ||--o{ products : "owns"
    companies ||--o{ reservations : "owns"
    companies ||--o{ stock_movements : "owns"

    customers ||--o{ reservations : "places"

    products ||--o{ reservation_items : "snapshotted in"
    products ||--o{ stock_movements : "tracked by"

    reservations ||--o{ reservation_items : "contains"
    reservations ||--o{ reservation_installments : "schedules"
    reservations ||--o{ reservation_payments : "receives"
    reservations ||--o{ payment_allocations : "tracks"
    reservations ||--o{ installment_balance_adjustments : "adjusts"
    reservations ||--o{ reservation_status_history : "audits"
    reservations ||--o{ stock_movements : "moves stock"

    reservation_payments ||--o{ payment_allocations : "distributes"
    reservation_payments ||--o{ installment_balance_adjustments : "triggers"
    reservation_payments }o--o| reservation_installments : "primary link"

    reservation_installments ||--o{ payment_allocations : "settled by"
    reservation_installments ||--o{ installment_balance_adjustments : "source/target"
```

> `system_admins` is platform-level and has no `company_id` foreign key. All other 15 tables are tenant-scoped.

---

## 3. Active Schema Reference (16 Tables)

In the tables below, `PG` denotes PostgreSQL types and `SQLite` denotes SQLite types where they differ (`TIMESTAMPTZ` ↔ `TIMESTAMP`, `UUID` ↔ `VARCHAR(36)`, `DOUBLE PRECISION` ↔ `REAL`).

### 3.1 Platform & Tenant Authentication

#### `system_admins`

Platform administrator accounts responsible for managing tenant companies.

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `name` | `VARCHAR(150)` | `NOT NULL` |
| `email` | `VARCHAR(150)` | `NOT NULL`, `UNIQUE` (`uq_system_admins_email`) |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` |
| `enabled` | `BOOLEAN` | `NOT NULL`, default `TRUE` / `1` |
| `last_login_at` | `TIMESTAMPTZ` / `TIMESTAMP` | Nullable |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL`, default `NOW()` / `CURRENT_TIMESTAMP` |
| `updated_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL`, default `NOW()` / `CURRENT_TIMESTAMP` |

- **Indexes:** `uq_system_admins_email_lower` on `(LOWER(email))`.

#### `companies`

Registered tenant companies.

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `tax_identifier` | `VARCHAR(14)` | `NOT NULL`, `UNIQUE`, length `11` or `14` |
| `cnpj` | `VARCHAR(14)` | Nullable, length `14` when set |
| `cpf` | `VARCHAR(11)` | Nullable, length `11` when set |
| `ctf_number` | `VARCHAR(30)` | Nullable, non-blank when set |
| `name` | `VARCHAR(150)` | `NOT NULL` |
| `legal_name` | `VARCHAR(150)` | Nullable |
| `email` | `VARCHAR(150)` | `NOT NULL` |
| `phone` | `VARCHAR(20)` | Nullable |
| `whatsapp` | `VARCHAR(20)` | Nullable |
| `website` | `VARCHAR(255)` | Nullable |
| `additional_information` | `TEXT` | Nullable |
| `postal_code` | `VARCHAR(8)` | Nullable |
| `street` | `VARCHAR(150)` | Nullable |
| `number` | `VARCHAR(20)` | Nullable |
| `complement` | `VARCHAR(100)` | Nullable |
| `neighborhood` | `VARCHAR(100)` | Nullable |
| `city` | `VARCHAR(100)` | Nullable |
| `state` | `VARCHAR(2)` | Nullable, length `2` when set |
| `status` | `VARCHAR(20)` | `NOT NULL`, default `'ACTIVE'`, `CHECK (status IN ('ACTIVE', 'INACTIVE'))` |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

- **Indexes:** `idx_companies_status`, `idx_companies_name`.

#### `company_accounts`

Single login account per registered company (1:1 with `companies`).

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, `UNIQUE`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `email` | `VARCHAR(150)` | `NOT NULL`, `UNIQUE` (`uq_company_accounts_email`) |
| `password_hash` | `VARCHAR(255)` | `NOT NULL` |
| `enabled` | `BOOLEAN` | `NOT NULL`, default `TRUE` / `1` |
| `last_login_at` | `TIMESTAMPTZ` / `TIMESTAMP` | Nullable |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

- **Constraints & Indexes:** `uq_company_accounts_company_and_id (company_id, id)`, `uq_company_accounts_email_lower (LOWER(email))`, `idx_company_accounts_company_id`.

---

### 3.2 Company Configuration & PDF Design

#### `company_settings`

Per-company timezone and branding configuration (logo metadata and hex color palette).

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, `UNIQUE`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `timezone` | `VARCHAR(64)` | `NOT NULL`, default `'America/Sao_Paulo'` |
| `logo_storage_key` | `VARCHAR(500)` | Nullable |
| `logo_content_type` | `VARCHAR(100)` | Nullable |
| `logo_width_pt` | `DOUBLE PRECISION` / `REAL` | Nullable |
| `logo_height_pt` | `DOUBLE PRECISION` / `REAL` | Nullable |
| `brand_primary_color` | `VARCHAR(7)` | Nullable, `#RRGGBB` hex format check |
| `brand_secondary_color` | `VARCHAR(7)` | Nullable, `#RRGGBB` hex format check |
| `brand_accent_color` | `VARCHAR(7)` | Nullable, `#RRGGBB` hex format check |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

> **Legacy unmapped columns:** For migration immutability, the physical `company_settings` table still retains the reminder columns created in PG `V9`/`V13` (SQLite `V1`): `automatic_reminders_enabled`, `reminder_days_before`, `reminder_days_after`, `max_reminders_per_installment`, `minimum_reminder_interval_days`, and `default_reminder_channel` (along with `idx_company_settings_auto_enabled`). These columns are no longer mapped by `CompanySettings.java` following the removal of the reminders module in PG `V20` / SQLite `V8`.

#### `company_pdf_settings`

Customizable PDF page layout and JSON-based header/footer design per company.

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, `UNIQUE`, FK → `companies(id)` (`ON DELETE CASCADE`) |
| `page_size` | `VARCHAR(20)` | `NOT NULL`, default `'A4'`, `CHECK (page_size IN ('A4', 'LETTER', 'LEGAL'))` |
| `page_orientation` | `VARCHAR(20)` | `NOT NULL`, default `'PORTRAIT'`, `CHECK (page_orientation IN ('PORTRAIT', 'LANDSCAPE'))` |
| `header_enabled` | `BOOLEAN` | `NOT NULL`, default `TRUE` / `1` |
| `header_design_json` | `TEXT` | Nullable |
| `footer_enabled` | `BOOLEAN` | `NOT NULL`, default `TRUE` / `1` |
| `footer_design_json` | `TEXT` | Nullable |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

#### `company_pdf_assets`

Tenant-scoped image assets referenced by PDF header/footer templates.

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE CASCADE`) |
| `file_name` | `VARCHAR(255)` | `NOT NULL` |
| `storage_key` | `VARCHAR(500)` | `NOT NULL`, `UNIQUE` |
| `content_type` | `VARCHAR(100)` | `NOT NULL` |
| `file_size` | `BIGINT` | `NOT NULL`, `CHECK (file_size > 0)` |
| `width_px` | `INTEGER` | Nullable |
| `height_px` | `INTEGER` | Nullable |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

- **Indexes:** `idx_company_pdf_assets_company_id`.

---

### 3.3 Customers, Catalog & Inventory

#### `customers`

Tenant-owned customer directory supporting both individuals (CPF) and companies (CNPJ) with soft deletion.

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `cpf` | `VARCHAR(14)` | `NOT NULL` (widened from `VARCHAR(11)` in PG `V22` / SQLite `V10` for legacy compatibility) |
| `customer_type` | `VARCHAR(20)` | `NOT NULL`, default `'INDIVIDUAL'` (`INDIVIDUAL` \| `COMPANY`) |
| `document_number` | `VARCHAR(14)` | `NOT NULL` (CPF or CNPJ digits) |
| `name` | `VARCHAR(150)` | `NOT NULL` |
| `photo` | `VARCHAR(500)` | Nullable (URL or API photo path) |
| `photo_storage_key` | `VARCHAR(500)` | Nullable |
| `photo_content_type` | `VARCHAR(100)` | Nullable |
| `whatsapp` | `VARCHAR(20)` | Nullable |
| `postal_code` | `VARCHAR(8)` | Nullable, length `8` when set |
| `street` | `VARCHAR(150)` | Nullable |
| `number` | `VARCHAR(20)` | Nullable |
| `complement` | `VARCHAR(100)` | Nullable |
| `neighborhood` | `VARCHAR(100)` | Nullable |
| `city` | `VARCHAR(100)` | Nullable |
| `state` | `VARCHAR(2)` | Nullable, length `2` when set |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `deleted_at` | `TIMESTAMPTZ` / `TIMESTAMP` | Nullable (soft delete) |

- **Constraints & Indexes:**
  - `uq_customers_company_and_id (company_id, id)`.
  - `uq_customers_company_document_number (company_id, document_number)` — enforces unique document numbers per company.
  - `uq_customers_company_cpf_active (company_id, cpf) WHERE deleted_at IS NULL`.
  - `idx_customers_company_id`, `idx_customers_company_name` (partial `WHERE deleted_at IS NULL`), `idx_customers_company_cpf`, `idx_customers_photo_storage_key` (partial `WHERE photo_storage_key IS NOT NULL`).
- **Note:** On PostgreSQL, `customer_type` is validated by the JPA enum and application layer; on SQLite, an explicit `CHECK (customer_type IN ('INDIVIDUAL', 'COMPANY'))` constraint was also added during the `V10` table rebuild.

#### `products`

Tenant-owned product catalog and live stock quantities with soft deletion.

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `name` | `VARCHAR(150)` | `NOT NULL` |
| `quantity` | `INTEGER` | `NOT NULL`, default `0`, `CHECK (quantity >= 0)` |
| `price` | `NUMERIC(12, 2)` | `NOT NULL`, `CHECK (price >= 0)` |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `deleted_at` | `TIMESTAMPTZ` / `TIMESTAMP` | Nullable (soft delete) |

- **Constraints & Indexes:** `uq_products_company_and_id (company_id, id)`, `idx_products_company_id`, `idx_products_company_name` (partial `WHERE deleted_at IS NULL`).

#### `stock_movements`

Immutable audit log of inventory changes.

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `product_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `products(company_id, id)` (`ON DELETE RESTRICT`) |
| `reservation_id` | `UUID` / `VARCHAR(36)` | Nullable (renamed from `sale_id` in PG `V23` / SQLite `V11`), composite FK → `reservations(company_id, id)` (`ON DELETE RESTRICT`) |
| `movement_type` | `VARCHAR(30)` | `NOT NULL`, `CHECK (movement_type IN ('SALE', 'PURCHASE', 'ADJUSTMENT', 'RETURN', 'CANCELLATION'))` |
| `quantity_change` | `INTEGER` | `NOT NULL`, `CHECK (quantity_change <> 0)` |
| `previous_quantity` | `INTEGER` | `NOT NULL`, `CHECK (previous_quantity >= 0)` |
| `new_quantity` | `INTEGER` | `NOT NULL`, `CHECK (new_quantity >= 0)` |
| `reason` | `VARCHAR(255)` | Nullable |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

- **Invariants & Indexes:**
  - `CHECK (previous_quantity + quantity_change = new_quantity)`.
  - `idx_stock_movements_company_id`, `idx_stock_movements_company_product_created`, `idx_stock_movements_company_created`, `idx_stock_movements_reservation_id` (partial `WHERE reservation_id IS NOT NULL`).
  - Retention/reporting indexes (`V31` PG / `V18` SQLite): `idx_stock_movements_company_reservation_created (company_id, created_at) WHERE reservation_id IS NOT NULL` and `idx_stock_movements_company_type_created (company_id, movement_type, created_at DESC)`.

---

### 3.4 Unified Sales/Reservations & Financial Ledger

#### `reservations`

Unified aggregate representing both reservations and finalized sales ("Salles").

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `customer_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `customers(company_id, id)` (`ON DELETE RESTRICT`) |
| `reservation_number` | `INTEGER` | `NOT NULL`, `CHECK (reservation_number > 0)`, unique per company |
| `reservation_date` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `expected_delivery_date` | `DATE` | Nullable |
| `total_amount` | `NUMERIC(12, 2)` | `NOT NULL`, `CHECK (total_amount >= 0)` |
| `discount_amount` | `NUMERIC(12, 2)` | `NOT NULL`, default `0.00`, `CHECK (discount_amount >= 0)` |
| `payment_day` | `INTEGER` | Nullable, `CHECK (payment_day IS NULL OR (payment_day >= 1 AND payment_day <= 31))` |
| `notes` | `TEXT` | Nullable |
| `status` | `VARCHAR(20)` | `NOT NULL`, default `'PENDING'`, `CHECK (status IN ('PENDING', 'CONFIRMED', 'SALLE', 'CANCELLED'))` |
| `origin` | `VARCHAR(20)` | `NOT NULL`, default `'RESERVATION'`, `CHECK (origin IN ('RESERVATION', 'SALLE'))` |
| `confirmed_at` | `TIMESTAMPTZ` / `TIMESTAMP` | Nullable |
| `salle_at` | `TIMESTAMPTZ` / `TIMESTAMP` | Nullable; required when `status = 'SALLE'` |
| `cancelled_at` | `TIMESTAMPTZ` / `TIMESTAMP` | Nullable; required iff `status = 'CANCELLED'` |
| `stock_allocated` | `BOOLEAN` | `NOT NULL`, default `TRUE` / `1` |
| `legacy_sale_number` | `INTEGER` | Nullable (set only on records migrated from `legacy_sales`) |
| `sale_name` | `VARCHAR(180)` | Nullable |
| `custom_name` | `BOOLEAN` | `NOT NULL`, default `FALSE` |
| `installment_configuration_mode` | `VARCHAR(20)` | `NOT NULL`, default `'EQUAL'`, `CHECK (... IN ('EQUAL', 'CUSTOM'))` |
| `client_request_id` | `VARCHAR(64)` | Nullable (idempotency key) |
| `version` | `BIGINT` | `NOT NULL`, default `0` (JPA `@Version` optimistic lock) |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

- **Constraints & Indexes:**
  - `uq_reservations_company_and_id (company_id, id)`.
  - `uq_reservations_company_reservation_number (company_id, reservation_number)`.
  - `uq_reservations_company_client_request_id (company_id, client_request_id) WHERE client_request_id IS NOT NULL`.
  - `idx_reservations_company_id`, `idx_reservations_company_customer`, `idx_reservations_company_status`, `idx_reservations_company_date`.

#### `reservation_items`

Line items with product name and price snapshots (unaffected by later catalog edits).

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `reservation_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservations(company_id, id)` (`ON DELETE CASCADE`) |
| `product_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `products(company_id, id)` (`ON DELETE RESTRICT`) |
| `product_name` | `VARCHAR(150)` | `NOT NULL` (historical snapshot) |
| `quantity` | `INTEGER` | `NOT NULL`, `CHECK (quantity > 0)` |
| `unit_price` | `NUMERIC(12, 2)` | `NOT NULL`, `CHECK (unit_price >= 0)` (catalog unit price snapshot) |
| `final_unit_price` | `NUMERIC(12, 2)` | `NOT NULL`, default `0`, `CHECK (final_unit_price >= 0)` (negotiated unit price, added PG `V35` / SQLite `V22`) |

- **Indexes:** `idx_reservation_items_company_reservation`, `idx_reservation_items_company_product`.

#### `reservation_installments`

Payment schedule entries linked to a reservation.

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `reservation_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservations(company_id, id)` (`ON DELETE RESTRICT`) |
| `installment_number` | `INTEGER` | `NOT NULL`, `CHECK (installment_number > 0)` |
| `amount` | `NUMERIC(12, 2)` | `NOT NULL`, `CHECK (amount >= 0)` (current effective amount) |
| `original_amount` | `NUMERIC(12, 2)` | `NOT NULL`, `CHECK (original_amount >= 0)` (baseline amount before balance adjustments) |
| `due_date` | `DATE` | Nullable |
| `manual_amount` | `BOOLEAN` | `NOT NULL`, default `FALSE` |
| `description` | `VARCHAR(180)` | Nullable |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `updated_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

- **Constraints & Indexes:** `uq_reservation_installments_company_and_id (company_id, id)`, `uq_reservation_installments_number (reservation_id, installment_number)`, `idx_reservation_installments_company_reservation_number`.

#### `reservation_payments`

Actual payments received from customers. One payment can be distributed across multiple installments via `payment_allocations`.

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `reservation_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservations(company_id, id)` (`ON DELETE RESTRICT`) |
| `reservation_installment_id` | `UUID` / `VARCHAR(36)` | Nullable, composite FK → `reservation_installments(company_id, id)` (`ON DELETE RESTRICT`) |
| `amount` | `NUMERIC(12, 2)` | `NOT NULL`, `CHECK (amount > 0)` |
| `payment_method` | `VARCHAR(30)` | `NOT NULL`, `CHECK (... IN ('PIX', 'CASH', 'CREDIT_CARD', 'DEBIT_CARD', 'BANK_TRANSFER', 'OTHER'))` |
| `payment_date` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |
| `status` | `VARCHAR(20)` | `NOT NULL`, default `'CONFIRMED'`, `CHECK (... IN ('CONFIRMED', 'CANCELLED', 'REFUNDED'))` |
| `transaction_reference` | `VARCHAR(150)` | Nullable |
| `notes` | `TEXT` | Nullable |
| `allocation_strategy` | `VARCHAR(20)` | Nullable, `CHECK (... IS NULL OR ... IN ('PROGRESSIVE', 'REGRESSIVE'))` |
| `remaining_balance_strategy` | `VARCHAR(30)` | Nullable, `CHECK (... IS NULL OR ... IN ('KEEP_ON_INSTALLMENT', 'NEXT_INSTALLMENT', 'FINAL_INSTALLMENTS'))` |
| `down_payment` | `BOOLEAN` | `NOT NULL`, default `FALSE` / `0` |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

- **Constraints & Indexes:**
  - `uq_reservation_payments_company_and_id (company_id, id)`.
  - `uq_reservation_payments_single_confirmed_down_payment (company_id, reservation_id) WHERE down_payment = TRUE/1 AND status = 'CONFIRMED'`.
  - `idx_reservation_payments_company_id`, `idx_reservation_payments_company_reservation`, `idx_reservation_payments_company_status`, `idx_reservation_payments_company_payment_date`, `idx_reservation_payments_company_installment`.

#### `payment_allocations`

Join/ledger table detailing how each payment is allocated across one or more installments (introduced in PG `V32` / SQLite `V19`).

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `payment_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservation_payments(company_id, id)` (`ON DELETE CASCADE`) |
| `reservation_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservations(company_id, id)` (`ON DELETE CASCADE`) |
| `installment_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservation_installments(company_id, id)` (`ON DELETE RESTRICT`) |
| `allocated_amount` | `NUMERIC(12, 2)` | `NOT NULL`, `CHECK (allocated_amount > 0)` |
| `allocation_order` | `INTEGER` | `NOT NULL`, `CHECK (allocation_order > 0)` |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

- **Constraints & Indexes:** `uq_payment_allocations_payment_installment (payment_id, installment_id)`, `idx_payment_allocations_company_payment`, `idx_payment_allocations_company_reservation`, `idx_payment_allocations_company_installment`.

#### `installment_balance_adjustments`

Audit trail for carrying remaining balances from a partially paid installment to another installment (introduced in PG `V32` / SQLite `V19`).

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `reservation_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservations(company_id, id)` (`ON DELETE CASCADE`) |
| `payment_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservation_payments(company_id, id)` (`ON DELETE CASCADE`) |
| `source_installment_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservation_installments(company_id, id)` (`ON DELETE RESTRICT`) |
| `target_installment_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservation_installments(company_id, id)` (`ON DELETE RESTRICT`) |
| `amount` | `NUMERIC(12, 2)` | `NOT NULL`, `CHECK (amount > 0)` |
| `strategy` | `VARCHAR(30)` | `NOT NULL`, `CHECK (strategy IN ('NEXT_INSTALLMENT', 'FINAL_INSTALLMENTS'))` |
| `reversed` | `BOOLEAN` | `NOT NULL`, default `FALSE` / `0` |
| `created_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

- **Indexes:** `idx_installment_balance_adj_company_payment`, `idx_installment_balance_adj_company_reservation`.

#### `reservation_status_history`

Immutable audit log of every reservation lifecycle transition.

| Column | Type (PG / SQLite) | Constraints / Default |
| --- | --- | --- |
| `id` | `UUID` / `VARCHAR(36)` | `PRIMARY KEY` |
| `company_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, FK → `companies(id)` (`ON DELETE RESTRICT`) |
| `reservation_id` | `UUID` / `VARCHAR(36)` | `NOT NULL`, composite FK → `reservations(company_id, id)` (`ON DELETE CASCADE`) |
| `from_status` | `VARCHAR(20)` | Nullable, `CHECK (... IS NULL OR ... IN ('PENDING', 'CONFIRMED', 'SALLE', 'CANCELLED'))` |
| `to_status` | `VARCHAR(20)` | `NOT NULL`, `CHECK (... IN ('PENDING', 'CONFIRMED', 'SALLE', 'CANCELLED'))` |
| `changed_by` | `VARCHAR(255)` | Nullable |
| `reason` | `TEXT` | Nullable |
| `changed_at` | `TIMESTAMPTZ` / `TIMESTAMP` | `NOT NULL` |

- **Indexes:** `idx_reservation_status_history_company_reservation (company_id, reservation_id, changed_at)`.

---

## 4. Archived & Removed Tables

| Tables | Status | Migration | Reason |
| --- | --- | --- | --- |
| `legacy_sales`, `legacy_sale_items`, `legacy_installments`, `legacy_payments` | **Archived** (unused by JPA, kept for audit) | PG `V23` / SQLite `V11` | Non-destructively unified into `reservations`, `reservation_items`, `reservation_installments`, and `reservation_payments` preserving original UUIDs |
| `reminders`, `reminder_attachments`, `reminder_deliveries`, `whatsapp_integrations`, `webhook_events` | **Dropped** | PG `V20` / SQLite `V8` | Removed built-in reminders & WhatsApp Cloud API module |
| `customer_credits`, `customer_credit_applications`, `customer_debits`, `payment_reconciliation_adjustments` | **Dropped** | PG `V32` / SQLite `V19` | Replaced by `payment_allocations` and `installment_balance_adjustments` |

---

## 5. PostgreSQL Setup & Local Infrastructure

### 5.1 Container & Init Files

- **[`Dockerfile.postgres`](../../Dockerfile.postgres):** Two-stage image build. Stage 1 compiles `gosu` `1.20` with `golang:1.26.12-alpine`; Stage 2 starts from `postgres:17-alpine3.25`, runs `apk upgrade --no-cache`, and installs the patched `gosu` binary.
- **[`docker-compose.yml`](../../docker-compose.yml):** Defines service `postgres` (container `financial-system-postgres`, image `financial-postgres:17-alpine`):
  - Bound to localhost only: `127.0.0.1:${POSTGRES_PORT:-5432}:5432`.
  - Named volume: `financial-system-postgres-data` mounted at `/var/lib/postgresql/data`.
  - Timezone environment: `TZ=America/Sao_Paulo` and `PGTZ=America/Sao_Paulo`.
  - Read-only init script mount: `./infrastructure/database/init:/docker-entrypoint-initdb.d:ro`.
  - Healthcheck: `pg_isready -U "${POSTGRES_USER}" -d "${POSTGRES_DB}"` (interval `10s`, timeout `5s`, retries `5`, start period `20s`).
- **[`infrastructure/database/init/01-database-settings.sql`](../../infrastructure/database/init/01-database-settings.sql):** Runs once on first volume initialization to set the database default timezone to `'America/Sao_Paulo'`. It intentionally creates **no schema objects**—Flyway owns all DDL.

### 5.2 Environment Variables

Copy [`.env.example`](../../.env.example) to `.env` before running Docker Compose or the backend:

| Variable | Example / Default | Purpose |
| --- | --- | --- |
| `POSTGRES_DB` | `finance_db` | Database name created by PostgreSQL |
| `POSTGRES_USER` | `finance_user` | Database user |
| `POSTGRES_PASSWORD` | *(required in `.env`)* | Password required by `docker-compose.yml` |
| `POSTGRES_PORT` | `5432` | Host port mapped to container port `5432` |
| `DB_URL` | `jdbc:postgresql://localhost:5432/finance_db` | Backend JDBC URL |
| `DB_USERNAME` | `${POSTGRES_USER}` | Backend datasource username |
| `DB_PASSWORD` | `${POSTGRES_PASSWORD}` | Backend datasource password |

### 5.3 Common Commands

```bash
# Start PostgreSQL and wait until healthy
docker compose up -d --wait postgres

# Check status and readiness
docker compose ps
docker compose exec -T postgres pg_isready -U finance_user -d finance_db

# Verify default database timezone
docker compose exec -T postgres psql -U finance_user -d finance_db -c "SHOW timezone;"

# Open interactive psql shell
docker compose exec postgres psql -U finance_user -d finance_db

# Stop and remove containers + local data volume (DESTRUCTIVE)
docker compose down -v
```

CI verifies the Compose setup on pull requests/pushes via [`.github/workflows/database-compose.yml`](../../.github/workflows/database-compose.yml) (bootstraps `.env` from `.env.example`, waits for health, checks `pg_isready`, verifies `SHOW timezone;`, and tears down the volume).

---

## 6. SQLite Desktop Runtime, Preflight & Backups

### 6.1 Runtime Configuration

Under the `desktop` Spring profile ([`application-desktop.yml`](../../backend/src/main/resources/application-desktop.yml)):

- **Default DB path:** `${APP_DESKTOP_DB_PATH:${user.home}/.financial-system/database/financial.db}`
- **JDBC URL flags:** `foreign_keys=on&journal_mode=WAL&busy_timeout=10000&synchronous=NORMAL`
- **HikariCP pool:** `maximum-pool-size: 4`, `connection-init-sql: PRAGMA foreign_keys = ON; PRAGMA busy_timeout = 10000;`
- **Hibernate:** `org.hibernate.community.dialect.SQLiteDialect`, `preferred_uuid_jdbc_type: VARCHAR`, `ddl-auto: validate`
- **Backups directory:** `${APP_DESKTOP_BACKUPS_DIR:${user.home}/.financial-system/backups}`
- **Storage directory:** `${APP_STORAGE_LOCAL_BASE_DIR:${user.home}/.financial-system/storage}`

### 6.2 Supporting Database Components

- **[`SqliteDirectoryInitializer.java`](../../backend/src/main/java/br/com/financial/config/SqliteDirectoryInitializer.java):** A `BeanFactoryPostProcessor` that creates the parent directory for any file-backed `jdbc:sqlite:` URL before HikariCP or Flyway opens the database file.
- **[`SqliteMigrationPreflightConfig.java`](../../backend/src/main/java/br/com/financial/config/SqliteMigrationPreflightConfig.java):** Active under `@Profile("desktop")`. Before running `flyway.migrate()`, it executes `PRAGMA integrity_check` and—if an existing database has pending migrations—creates an automatic safety archive named `safety-pre-migration-v<current>-<yyyyMMdd-HHmmss>.zip` in `app.desktop.backups-dir`.
- **[`sql-error-codes.xml`](../../backend/src/main/resources/sql-error-codes.xml):** Adds Spring JDBC error-code mappings for SQLite (`19` → `DataIntegrityViolationException`, `5,6` → `CannotAcquireLockException`, `1` → bad SQL grammar, `10,11,13,14` → resource failure) so exception handling matches PostgreSQL.
- **[`DesktopBackupArchive.java`](../../backend/src/main/java/br/com/financial/desktop/DesktopBackupArchive.java):** Creates consistent hot snapshots via `VACUUM INTO` and packages a version-`2` ZIP archive containing:
  - `manifest.json` (product name, app version, schema version, timestamp, SHA-256 checksum of the SQLite snapshot, tracked table row counts, format version, encryption flag, attachment count).
  - `financial.db` (plaintext) or `financial.db.enc` (encrypted).
  - `files/*` (local storage attachments, extracted with path-traversal protection).
- **[`BackupCrypto.java`](../../backend/src/main/java/br/com/financial/desktop/BackupCrypto.java):** Encrypts/decrypts `financial.db.enc` using `AES/GCM/NoPadding` (256-bit key, 128-bit GCM tag) derived with `PBKDF2WithHmacSHA256` (`65,536` iterations). Binary payload layout: `[16-byte salt][12-byte IV][ciphertext + 16-byte GCM tag]`.

---

## 7. Flyway Migrations & Dual-Engine Parity

### 7.1 Side-by-Side Migration Mapping

SQLite `V1` consolidates PostgreSQL `V1`–`V13`, and SQLite `V16` consolidates PostgreSQL `V28`–`V29`.

| PostgreSQL Migration | SQLite Migration | Summary |
| --- | --- | --- |
| `V1__create_system_admins_and_companies.sql` – `V13__support_external_reminders.sql` | `V1__initial_sqlite_schema.sql` | Base schema: admins, companies, accounts, customers, products, stock movements, legacy sales/installments/payments, settings, and initial reminder/WhatsApp tables |
| `V14__add_file_storage_metadata.sql` | `V2__add_file_storage_metadata.sql` | Storage key & content type metadata for customer photos and reminder attachments |
| `V15__create_reservations.sql` | `V3__create_reservations.sql` | Creates `reservations`, `reservation_items`, `reservation_payments` |
| `V16__add_sale_payment_day.sql` | `V4__add_sale_payment_day.sql` | Adds nullable `payment_day` (1–28) on `sales` |
| `V17__add_transaction_and_reservation_installment_numbering.sql` | `V5__add_transaction_and_reservation_installment_numbering.sql` | Per-company `sale_number`/`reservation_number`, `reservation_installments`, and installment FK on `reservation_payments` |
| `V18__add_company_branding.sql` | `V6__add_company_branding.sql` | Logo metadata and hex brand colors on `company_settings` |
| `V19__add_company_identification_fields.sql` | `V7__add_company_identification_fields.sql` | Optional `cnpj`, `cpf`, `ctf_number` columns on `companies` with backfill |
| `V20__remove_reminders_and_whatsapp_cloud.sql` | `V8__remove_reminders_and_whatsapp_cloud.sql` | Drops reminder & WhatsApp Cloud tables |
| `V21__add_payment_reconciliation_credits_debits.sql` | `V9__add_payment_reconciliation_credits_debits.sql` (+ `.conf`) | Adds `original_amount` on installments and creates credit/debit reconciliation tables (later dropped in PG `V32` / SQLite `V19`) |
| `V22__add_customer_type_and_document_number.sql` | `V10__add_customer_type_and_document_number.sql` (+ `.conf`) | Widens `cpf` to `VARCHAR(14)`, adds `customer_type` & unique `document_number` |
| `V23__unify_sales_into_reservations.sql` | `V11__unify_sales_into_reservations.sql` (+ `.conf`) | Non-destructively merges `sales` into `reservations`, renames `sale_id` → `reservation_id`, adds `reservation_status_history`, archives `legacy_*` tables |
| `V24__add_company_profile_fields_and_pdf_settings.sql` | `V12__add_company_profile_fields_and_pdf_settings.sql` | Adds company profile fields and creates `company_pdf_settings` |
| `V25__create_company_pdf_assets.sql` | `V13__create_company_pdf_assets.sql` | Adds logo dimensions on `company_settings` and creates `company_pdf_assets` |
| `V26__add_reservation_origin.sql` | `V14__add_reservation_origin.sql` | Adds `origin` (`RESERVATION` \| `SALLE`) |
| `V27__add_reservation_sale_name.sql` | `V15__add_reservation_sale_name.sql` | Adds `sale_name` and `custom_name` |
| `V28__remove_completed_reservation_status.sql` + `V29__drop_completed_reservation_constraints_and_column.sql` | `V16__remove_completed_reservation_status.sql` | Migrates `COMPLETED` → `SALLE` and drops `completed_at` & obsolete constraints |
| `V30__add_flexible_installment_schedule_fields.sql` | `V17__add_flexible_installment_schedule_fields.sql` | Adds `installment_configuration_mode`, `manual_amount`, `description` |
| `V31__add_stock_movement_retention_indexes.sql` | `V18__add_stock_movement_retention_indexes.sql` | Adds retention cleanup & reporting indexes on `stock_movements` |
| `V32__payment_allocations_and_remove_customer_credits.sql` | `V19__payment_allocations_and_remove_customer_credits.sql` | Adds `reservations.version`, payment strategies, `payment_allocations`, `installment_balance_adjustments`; drops credit/debit tables |
| `V33__allow_payment_day_up_to_31.sql` | `V20__allow_payment_day_up_to_31.sql` (+ `.conf`) | Expands `payment_day` check constraint from `1..28` to `1..31` |
| `V34__add_down_payment_and_idempotency_fields.sql` | `V21__add_down_payment_and_idempotency_fields.sql` | Adds `client_request_id` and `down_payment` with partial unique indexes |
| `V35__add_reservation_item_final_unit_price.sql` | `V22__add_reservation_item_final_unit_price.sql` | Adds and backfills `final_unit_price` on `reservation_items` |

### 7.2 SQLite Table-Rebuild Migrations (`.conf` files)

SQLite cannot alter `CHECK` constraints or column types in place. Migrations `V9`, `V10`, `V11`, and `V20` rebuild tables via `<table>_new` → copy → drop → rename → recreate indexes, and are paired with a Flyway `.conf` sidecar file setting:

```properties
executeInTransaction=false
```

This allows `PRAGMA foreign_keys = OFF` / `PRAGMA foreign_keys = ON` to take effect outside a SQLite transaction.

### 7.3 Migration Authoring Rules

1. **Never edit an already-applied migration**—always create a new versioned script (`V<next>__description.sql`).
2. **Maintain dual-engine parity**—every schema change requires both a PostgreSQL migration and a matching SQLite migration.
3. **Preserve tenant isolation**—add `company_id`, `UNIQUE (company_id, id)` on new parents, and composite foreign keys on children.
4. **Never destroy historical financial data**—prefer non-destructive backfills, renames, or archival tables.
5. **Keep Hibernate validation green**—both engines run with `ddl-auto: validate` and `validate-on-migrate: true`.

---

## 8. Data Retention & Cleanup Jobs

### 8.1 Stock Movement Retention (`StockMovementRetentionCleanupService`)

Implemented in [`StockMovementRetentionCleanupService.java`](../../backend/src/main/java/br/com/financial/inventory/service/StockMovementRetentionCleanupService.java):

| Property | Default | Description |
| --- | --- | --- |
| `app.inventory.retention.cleanup-enabled` | `true` (`false` in test profiles) | Enables the scheduled cleanup job |
| `app.inventory.retention.cleanup-cron` | `0 30 2 * * *` (UTC) | Daily execution schedule |
| `app.inventory.retention.paid-transaction-cleanup-months` | `6` | Age threshold for purging eligible `stock_movements` |
| `app.inventory.retention.report-retention-months` | `24` | Lookback window used for retention reporting queries |

- Deletes `stock_movements` older than the cutoff **only** when linked to a non-cancelled reservation whose `CONFIRMED` payments cover `total_amount` (fully paid).
- Evaluates cutoffs using each company's configured timezone (`company_settings.timezone`).
- Never modifies `products.quantity` or deletes reservations, installments, payments, or products.
- Supported by the partial/composite indexes added in PG `V31` / SQLite `V18`.

### 8.2 Storage Orphan Cleanup (`StorageOrphanCleanupService`)

Removes unreferenced uploaded files on disk after a grace period (`app.storage.orphan-grace-period-hours`, default `24`) based on the storage keys stored in `customers`, `company_settings`, and `company_pdf_assets`. Toggleable via `app.storage.orphan-cleanup-enabled` (disabled in test profiles).

---

## 9. Testing & Verification

Integration tests verify both database engines with `ddl-auto: validate` and full Flyway execution:

- **PostgreSQL (Testcontainers):**
  - Base class: [`AbstractIntegrationTest.java`](../../backend/src/test/java/br/com/financial/support/AbstractIntegrationTest.java) (starts `postgres:17-alpine` with profile `test` from [`application-test.yml`](../../backend/src/test/resources/application-test.yml)).
  - Key suites: `FlywaySchemaAndConstraintsIntegrationTest`, `PostgresV28AndV29MigrationIntegrationTest`, `TenantIsolationIntegrationTest`, `PaymentAllocationIntegrationTest`, `DownPaymentIntegrationTest`, `StockMovementRetentionIntegrationTest`.
- **SQLite (Desktop):**
  - Base class: [`AbstractSqliteIntegrationTest.java`](../../backend/src/test/java/br/com/financial/support/AbstractSqliteIntegrationTest.java) (temp file DB with profiles `desktop,desktop-test` from [`application-desktop-test.yml`](../../backend/src/test/resources/application-desktop-test.yml)).
  - Key suites: `SqliteSchemaAndConstraintsIntegrationTest`, `SqliteV16MigrationIntegrationTest`, `SqliteBackupAndRestoreProtectionIntegrationTest`, `SqliteCustomerDocumentUniquenessIntegrationTest`, `SqlitePaymentAllocationIntegrationTest`, `SqliteStockMovementRetentionIntegrationTest`, `SqliteUnifiedReservationAndPdfDesignIntegrationTest`.

### Running Database Tests

```powershell
# Full backend test suite (Windows PowerShell)
cd backend
.\mvnw.cmd test

# Targeted PostgreSQL & SQLite schema/migration tests
.\mvnw.cmd test -Dtest=FlywaySchemaAndConstraintsIntegrationTest,PostgresV28AndV29MigrationIntegrationTest,SqliteSchemaAndConstraintsIntegrationTest,SqliteV16MigrationIntegrationTest
```

```bash
# Linux / macOS
cd backend
./mvnw test -Dtest=FlywaySchemaAndConstraintsIntegrationTest,SqliteSchemaAndConstraintsIntegrationTest
```

---

## Related Files

- [Project Overview (`README.md`)](../../README.md)
- [PostgreSQL Dockerfile (`Dockerfile.postgres`)](../../Dockerfile.postgres)
- [Docker Compose (`docker-compose.yml`)](../../docker-compose.yml)
- [PostgreSQL Init Script (`infrastructure/database/init/01-database-settings.sql`)](../../infrastructure/database/init/01-database-settings.sql)
- [Backend Base Config (`backend/src/main/resources/application.yml`)](../../backend/src/main/resources/application.yml)
- [Backend Desktop Config (`backend/src/main/resources/application-desktop.yml`)](../../backend/src/main/resources/application-desktop.yml)
- [SQLite Error Codes (`backend/src/main/resources/sql-error-codes.xml`)](../../backend/src/main/resources/sql-error-codes.xml)
