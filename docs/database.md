# Database Design

## 1. Database choice

Use PostgreSQL as the primary database, with Flyway migrations and
Spring Data JPA/Hibernate.

Use: - `NUMERIC(19, 2)` or an explicitly justified precision for
monetary values. - Java `BigDecimal` for money. - `DATE` for date-only
business concepts such as due dates. - `TIMESTAMPTZ` for event
timestamps. - Foreign keys and unique constraints for relational
integrity.

Choose precision and rounding rules deliberately. Document rounding
behavior for discounts, taxes and allocations.

## 2. Core entities

  Entity                 Purpose
  ---------------------- -----------------------------------------------
  Company                Company identity and settings
  User                   Application users
  Role                   Roles
  Permission             Permission definitions
  UserRole               User-role assignments
  Customer               Customer profiles
  Supplier               Supplier profiles
  Product                Products and services
  ProductCategory        Product categories
  InventoryMovement      Stock changes with reason, actor, and timestamp
  Sale                   Sale header
  SaleItem               Sale line items
  AccountReceivable      Customer obligation
  AccountPayable         Business obligation
  Payment                Actual payment/receipt
  PaymentAllocation      Allocation of a payment to an obligation
  ExpenseCategory        Expense classification
  Employee               Employee profile
  Payslip                Internal employee payment statement
  Negotiation            Commercial negotiation
  NegotiationNote        Negotiation timeline entries
  Attachment             File metadata
  Notification           Notification event and delivery status
  NotificationTemplate   Message templates
  AuditEvent             Sensitive action history
  RefreshToken           Revocable refresh-token records, if persisted

The exact schema may evolve during implementation. Keep migrations
backward-compatible where practical.
Customer records use the collaborator profile fields in the API. CPF is
unique; the optional Criatório association is an unvalidated UUID
reference until a Criatório table is introduced. Existing customer data
that cannot be mapped to the required profile fields is retained in
legacy columns and must be completed through the API.
Supplier records include optional bank/branch/account and PIX destination
details plus a preferred payment method and default payment term in days.
The `companies` table supports multiple independent tenant organizations.
It stores legal/display names, ISO currency code, IANA timezone, active
status (`is_active`, `deactivated_at`), and optional contact email, phone,
and address. Authentication accounts live in `auth_accounts`
(`SYSTEM_ADMINISTRATOR` with `company_id IS NULL`, or `COMPANY` with a
unique `company_id` 1:1 link to `companies`). Legacy `users`, `roles`,
`user_roles`, and `accounts` tables were retired in Flyway migration `V25`.
The `audit_events` table stores actor ID (nullable for failed
authentication attempts), action, resource type/ID, and UTC event
timestamp. It deliberately excludes request bodies and credential or
personal-data payloads. Application mutations and their audit records
are committed atomically; failed-login records use an independent
transaction so they survive the rejected login.

## 3. Initial entity relationship diagram

The diagram is a logical starting point, not a finalized migration
schema. Authentication/authorization tables, audit metadata, and
notification delivery details are omitted for readability.
The payment, inventory, and reporting choices are captured in
[ADR 0003](./adr/0003-payment-and-allocation-model.md),
[ADR 0004](./adr/0004-inventory-quantity-tracking.md), and
[ADR 0005](./adr/0005-cash-and-accrual-reporting.md).

```mermaid
erDiagram
    COMPANY ||--o{ USER : employs
    COMPANY ||--o{ CUSTOMER : serves
    COMPANY ||--o{ SUPPLIER : uses
    COMPANY ||--o{ PRODUCT : catalogs
    COMPANY ||--o{ SALE : records
    COMPANY ||--o{ EXPENSE : records
    CUSTOMER ||--o{ SALE : places
    SALE ||--|{ SALE_ITEM : contains
    PRODUCT ||--o{ SALE_ITEM : sold_as
    PRODUCT ||--o{ INVENTORY_MOVEMENT : tracks
    SALE ||--o{ ACCOUNT_RECEIVABLE : creates
    SUPPLIER o|--o{ EXPENSE : receives
    EXPENSE ||--o{ ACCOUNT_PAYABLE : creates
    ACCOUNT_RECEIVABLE ||--o{ PAYMENT_ALLOCATION : settled_by
    ACCOUNT_PAYABLE ||--o{ PAYMENT_ALLOCATION : settled_by
    PAYMENT ||--o{ PAYMENT_ALLOCATION : allocates
    ACCOUNT_RECEIVABLE ||--o{ WRITE_OFF : reduced_by
    ACCOUNT_PAYABLE ||--o{ WRITE_OFF : reduced_by

    COMPANY {
        uuid id PK
        string name
        string timezone
        string currency
    }
    USER {
        uuid id PK
        uuid company_id FK
        string status
    }
    CUSTOMER {
        uuid id PK
        uuid company_id FK
        string name
        string status
    }
    SUPPLIER {
        uuid id PK
        uuid company_id FK
        string legal_name
        string trade_name
        string tax_document UK
        string contact_name
        string email
        string phone
        string cep
        string street
        string address_number
        string complement
        string neighborhood
        string city
        string state
        string notes
        boolean is_active
        datetime created_at
        datetime updated_at
    }
    PRODUCT {
        uuid id PK
        string kind
        string code
        string description
        string ncm
        string cst_csosn
        string cfop
        string unit
        decimal quantity_on_hand
        decimal unit_price
        decimal total_price
        decimal discount
        decimal icms_base
        decimal icms_value
        decimal ipi_value
        decimal issqn_base
        decimal issqn_value
        boolean is_active
    }
    INVENTORY_MOVEMENT {
        uuid id PK
        uuid product_id FK
        decimal quantity_delta
        string reason
        uuid actor_id FK
        datetime occurred_at
    }
    SALE {
        uuid id PK
        uuid customer_id FK
        string status
        decimal total
        date sale_date
    }
    SALE_ITEM {
        uuid id PK
        uuid sale_id FK
        uuid product_id FK
        decimal quantity
        decimal unit_price
        decimal discount
    }
    ACCOUNT_RECEIVABLE {
        uuid id PK
        uuid sale_id FK
        decimal original_amount
        decimal outstanding_amount
        date due_date
        string status
    }
    EXPENSE {
        uuid id PK
        uuid supplier_id FK
        decimal amount
        date recognition_date
        string category
    }
    ACCOUNT_PAYABLE {
        uuid id PK
        uuid expense_id FK
        decimal original_amount
        decimal outstanding_amount
        date due_date
        string status
    }
    PAYMENT {
        uuid id PK
        string direction
        decimal amount
        date payment_date
        string method
        boolean is_refund
        uuid reverses_payment_id FK
    }
    PAYMENT_ALLOCATION {
        uuid id PK
        uuid payment_id FK
        uuid receivable_id FK
        uuid payable_id FK
        decimal amount
    }
    WRITE_OFF {
        uuid id PK
        uuid receivable_id FK
        uuid payable_id FK
        decimal amount
        boolean is_write_off
        date written_off_at
        string reason
    }
```

`PAYMENT.direction` distinguishes receipts from disbursements.
`PAYMENT_ALLOCATION` must reference exactly one receivable or payable
(enforce with a database check constraint), and its allocations must
not exceed either the payment amount or the obligation's remaining
balance. A posted settlement payment must have at least one allocation;
refund or reversal events may have none. A refund is recorded as a
separate payment with `is_refund` set and a link to the original
payment when applicable. A `WRITE_OFF` row has `is_write_off` set and
references exactly one receivable or payable; it records non-cash
settlement separately from payment and is retained with its audit
history. Inventory movement rows are the history of quantity changes,
while the product quantity is the current balance.

Multi-company ownership (`company_id UUID NOT NULL REFERENCES companies(id)`)
is enforced on every company-owned operational table and backed by
composite foreign keys `(company_id, <parent_id>)` (migration `V24`).
Always derive `companyId` from the verified JWT principal; never accept a
client-supplied company ID as authorization.

The catalog persists products and services in `products`, distinguished
by `kind`. Product-only fiscal codes and stock are null for services;
service-only ISSQN fields are null for products. The API represents
fiscal codes as strings and decimal values as `NUMERIC(19, 4)`, preserving
leading zeros and decimal precision. A product's `quantity_on_hand` is
the current stock; each change has an immutable `inventory_movements`
row with signed delta, reason, actor, and timestamp. Service records have
no inventory balance or movements. Extracted invoice lines are persisted
in `invoice_line_items`, linked to their catalog item (`product_id`),
preserving the verbatim invoice description and line `quantity` (including
service quantities) alongside the applicable product or service tax fields.
The API locks the product row while applying a movement so concurrent
updates cannot overwrite the balance. Initial positive stock is recorded
as an opening movement.

## 4. Sale-to-receivable-to-payment lifecycle

1. Create a draft sale for an active customer and validate each item,
   price, quantity, discount, and available stock on the backend.
2. Confirm/post the sale. In one database transaction, persist the
   sale and line items, create its receivable installment(s), and
   record the corresponding stock movements when inventory is tracked.
   The operation either completes fully or leaves no partial records.
3. Each receivable represents an installment and remains open until
   allocated payments settle it, it is explicitly cancelled, or its
   remaining balance is explicitly written off. Its outstanding
   balance is derived from the original amount, allocations, reversals,
   and write-off events.
4. Record each receipt as a payment event, then allocate it to one or
   more receivables in the same transaction. Support partial payments;
   never treat a status edit as a payment.
5. Recalculate receivable and sale status from their valid events.
   Keep the source sale, receipt, allocation, and audit history. If a
   posted event needs correction, use a requested, auditable reversal
   rather than deleting or overwriting it.
6. A refund is a separately recorded payment event identified as a
   refund and linked to the original payment when possible. A refund
   does not erase the sale or its original receipt.

Stock availability rules for sale confirmation, behavior on insufficient
stock, and whether a refund restores stock still require explicit
business policy before implementation.

## 5. Financial status transitions

Transitions below are the initial allowed model. Status changes must be
performed by backend business operations and audited; clients cannot
set status directly. “By request” means an explicit user action with an
actor and reason, not a scheduled or implicit cancellation/reversal.

| Record | Allowed transitions | Rules |
| --- | --- | --- |
| Sale | `draft -> pending`; `pending -> partially_paid, paid, overdue`; `partially_paid -> paid, overdue`; `overdue -> partially_paid, paid`; eligible unposted sale `draft -> cancelled`; posted sale `pending/partially_paid/paid/overdue -> cancelled` only through a requested cancellation and reversal operation; `paid -> refunded` only when fully refunded | `partially_paid`, `paid`, and `overdue` reflect linked receivables and payments. `overdue` is derived from due dates and outstanding balance. Cancellation is only on explicit request. Partial refunds retain the payment/refund history and do not imply that the entire sale is `refunded`. |
| Receivable | `open -> partially_paid, paid, overdue, cancelled, written_off`; `partially_paid -> paid, overdue, cancelled, written_off`; `overdue -> partially_paid, paid, cancelled, written_off` | `overdue` is derived when the due date has passed and a balance remains. Cancellation is only on explicit request. A write-off is an explicit `WRITE_OFF` event with `is_write_off` set and audit information, never a settlement payment. Reopen or correction requires a reversal event rather than erasure. |
| Payable | `open -> partially_paid, paid, overdue, cancelled, written_off`; `partially_paid -> paid, overdue, cancelled, written_off`; `overdue -> partially_paid, paid, cancelled, written_off` | Same balance, overdue, request, write-off, and audit rules as a receivable. |
| Payment | `pending -> posted`; `posted -> reversed` only on explicit request | Keep the original posted event immutable. Show it as `reversed` only when a linked compensating event fully reverses it; update affected allocations/balances atomically without deleting the original. Duplicate posting requests must be idempotent. |
| Expense | `draft -> posted`; `posted -> cancelled` only through an explicit request and auditable correction | A posted expense is not removed to simulate a refund or payment. Its recognition date and linked payable remain traceable. |

`open` is the canonical initial receivable/payable status; use the same
term consistently in API and persistence even if the UI localizes it as
“pending”. For receivables and payables, store stable states and derive
overdue from due date plus outstanding balance, avoiding a stale
scheduled status. Persisted state enums and transition coverage must be
reviewed with the first migrations and tests.

The initial write-off model closes an obligation's remaining balance
and sets its write-off indicator; partial write-offs are not defined for
the MVP. Record the actor, timestamp, and reason in the audit history.
If partial write-offs become a requirement, model them as explicit
amount-bearing events before implementation.

## 6. Important modeling rules

### Sales and receivables

A sale is the commercial record. A receivable is the amount due from a
customer. A payment is the actual money received. These are not
interchangeable.

A sale may create one or more receivables according to its payment
terms. A receivable may be settled by multiple partial payments.

### Payment allocation

Use a payment allocation record to connect a payment to one or more
obligations. Validate that allocations do not exceed the payment amount
or the remaining amount due, except through an explicitly designed
credit/refund workflow.

### Expenses and payables

An expense records the business cost and its accounting/business
classification. A payable represents an amount due. A
disbursement/payment records money actually paid. Document the
recognition policy and avoid double-counting.

### Cancellation and refunds

Do not physically delete posted financial records. Use status
transitions, cancellation records, reversals or refund records with
actor, timestamp and reason.

### Audit

Audit sensitive create/update/cancel/refund/payment actions. Store only
the personal data necessary for traceability and never store credentials
or tokens.

## 7. Suggested common columns

For applicable business tables: - `id` (UUID primary key). -
`company_id` (required tenant ownership column referencing `companies(id)`).
- `created_at`. - `created_by` (actor ID referencing `auth_accounts(id)`). -
`updated_at`. - `updated_by`. - `status` where relevant. - `version` for
optimistic locking where concurrent updates are possible.

Do not add meaningless columns to every table; define fields according
to the entity's lifecycle.

## 8. Indexes and constraints

Consider indexes for: - Customer name and tax identifier. - Product
SKU. - Sale number and sale date. - Receivable due date and status. -
Payable due date and status. - Payment date and reference. - Negotiation
customer, status and follow-up date. - Notification status and scheduled
time. - Audit entity type, entity ID and timestamp.

Enforce unique constraints for business identifiers such as sale numbers
and product SKUs where required.

Use database constraints for non-negative quantities and amounts where
appropriate. Validate state transitions in the service layer as well.

## 9. Migrations

All schema changes must be delivered through Flyway migrations, for
example:

``` text
backend/src/main/resources/db/migration/
├── V1__create_company_and_users.sql
├── V2__create_customers_and_suppliers.sql
├── V3__create_products_and_inventory.sql
├── V4__create_sales_and_sale_items.sql
├── V5__create_financial_obligations_and_payments.sql
└── V6__create_negotiations_and_notifications.sql
```

Migration names are illustrative. Never edit an already-applied
production migration; create a new migration.

## 10. Backup and recovery

Define: - Backup frequency. - Retention period. - Encrypted off-site
storage. - Access restrictions. - Restore procedure. - Recovery Point
Objective (RPO). - Recovery Time Objective (RTO).

Test restoration regularly. A backup that has never been restored is not
a verified recovery plan.
