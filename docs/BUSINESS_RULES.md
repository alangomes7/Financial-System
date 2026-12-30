# Business Rules & Domain Logic

> Source of truth: [README.md](../README.md)

## 1. Core Domain Separation Principle

The domain model strictly separates independent business concepts:

> **A sale is not a payment. An installment is not a payment. A stock quantity is not a stock movement. A reminder is not a payment status.**

Keeping these concepts separate preserves financial integrity, full auditability, historical accuracy, and future extensibility.

---

## 2. Multi-Tenancy & Account Governance

### 2.1 System Hierarchy

```text
FINANCIAL SYSTEM
│
├── SYSTEM ADMINISTRATOR
│   ├── Register companies
│   ├── Update company information
│   ├── Activate companies
│   └── Deactivate companies
│
├── COMPANY A
│   ├── Company Account
│   ├── Customers
│   ├── Products
│   ├── Inventory
│   ├── Sales
│   ├── Installments
│   ├── Payments
│   └── Reminders
│
└── COMPANY B
    ├── Company Account
    ├── Customers
    ├── Products
    ├── Inventory
    ├── Sales
    ├── Installments
    ├── Payments
    └── Reminders
```

### 2.2 Multi-Tenant Isolation Rules

All companies share the same PostgreSQL database and schema, but every company-owned record (customers, products, stock movements, sales, sale items, installments, payments, reminders, company settings) must contain a `company_id` referencing its owner.

- The backend must never allow one company to access another company's records.
- `company_id` must always be resolved from the authenticated security context—never from frontend-supplied `company_id` values.
- Company ownership must be validated on every relevant operation.

### 2.3 User & Authentication Model

| Account Type | Responsibilities |
|---|---|
| **System Administrator** | Platform-level company management (register, update, activate, deactivate, view companies) |
| **Company Account** | Company-level internal business operations |

**Authentication & Access Rules:**
1. Each company must have **exactly one** company account in the initial version.
2. A company account cannot access platform administration.
3. A company account can only access its own business data.
4. Company identification must come from the authenticated security context, not from client-supplied `company_id` values.
5. Account access must respect the company's activation status (`ACTIVE` / `INACTIVE`).
6. `company_accounts.email` must be globally unique; `company_accounts.company_id` must be unique.
7. Company `tax_identifier` (CPF or CNPJ) must be stored as a string and validated before registration.
8. Employee accounts and multiple users per company are outside the initial scope.

---

## 3. Domain Business Rules by Module

### 3.1 Customer Management

- A customer belongs to exactly one company.
- CPF is **not optional**, must be validated, and must be unique within the company when provided.
- Customers can have multiple sales.
- Customer deletion is performed via soft deletion (`deleted_at`) and must **never** remove financial history.

### 3.2 Product Management

- Products belong to one company.
- `quantity` cannot be negative (`>= 0`).
- `price` cannot be negative (`>= 0`).
- Product names and unit prices must be copied (snapshotted) into `sale_items` at sale time.
- Historical sales must not change when a product's name or price is later updated or the product is soft-deleted (`deleted_at`).

### 3.3 Inventory Management

The system maintains both the current product `quantity` and an append-only `stock_movements` history (`SALE`, `PURCHASE`, `ADJUSTMENT`, `RETURN`, `CANCELLATION`).

- Confirming a sale automatically deducts stock.
- Insufficient stock must prevent sale confirmation.
- Stock must never become negative.
- Every stock change must create a corresponding `stock_movements` record with `previous_quantity`, `quantity_change`, `new_quantity`, `movement_type`, and `reason`.
- Cancelling a confirmed sale restores the deducted stock (creating a `CANCELLATION` movement).
- Stock updates must be transactional; two concurrent sales must not oversell the same stock.

### 3.4 Sales Management

- A sale must belong to one customer of the same company.
- A sale can contain multiple `sale_items`.
- `sale_items` preserve `product_name` and `unit_price` historical snapshots.
- Sale totals and subtotals must always be calculated by the backend.
- Sale confirmation triggers stock deduction.
- Cancelling a confirmed sale restores stock.
- Cancelled sales must retain their historical records (`cancelled_at`).

### 3.5 Installment Management

- A sale can generate one or multiple installments (`UNIQUE (sale_id, installment_number)`).
- Installment status is derived from the installment `amount`, confirmed `payments`, and `due_date`:

| Status | Condition |
|---|---|
| `PENDING` | No payment received and not overdue |
| `PARTIALLY_PAID` | Some amount received |
| `PAID` | Fully settled |
| `OVERDUE` | Outstanding balance and due date passed |

- **Partially paid & overdue rule:** An installment can remain `PARTIALLY_PAID` while also being overdue in terms of its remaining balance. The system should expose this overdue condition separately when necessary.

### 3.6 Payment Management

- One installment can receive multiple payments.
- For the initial version, each payment belongs to **exactly one** installment.
- The `payment_method` (`PIX`, `CASH`, `CREDIT_CARD`, `DEBIT_CARD`, `BANK_TRANSFER`, `OTHER`) belongs to each individual payment transaction, not to the sale or installment.
- Payment statuses are `CONFIRMED`, `CANCELLED`, and `REFUNDED`.
- **Only `CONFIRMED` payments** contribute to the settled balance; `CANCELLED` (or `REFUNDED`) payments do not.

#### Worked Partial Payment Example

An installment has an original value of **R$300**:

| Payment | Method | Amount |
|---|---|---:|
| Payment 1 | `PIX` | R$100 |
| Payment 2 | `CASH` | R$50 |
| Payment 3 | `CREDIT_CARD` | R$50 |
| **Total received** | | **R$200** |
| **Outstanding balance** | | **R$100** |

```text
Outstanding Balance = Installment Amount - Confirmed Payments
                    = R$300 - R$200
                    = R$100
```

### 3.7 Payment Reminders & Company Settings

- Supported channel in initial version: `WHATSAPP`.
- Trigger types: `MANUAL` and `AUTOMATIC`.
- Reminder statuses: `SCHEDULED`, `PENDING`, `PROCESSING`, `SENT`, `FAILED`, `CANCELLED`.
- **Manual Reminders (7 steps):**
  1. Company selects an installment.
  2. System retrieves customer information.
  3. System prepares a reminder message.
  4. Company can edit the message.
  5. Company can attach PDF documents or images (stored in external object storage, with metadata in `reminder_attachments`).
  6. Company confirms sending.
  7. System records the sending result.
- **Automatic Reminders (7 steps):**
  1. A scheduled backend job identifies eligible installments (e.g., paid installments must never receive overdue reminders).
  2. System calculates outstanding balances.
  3. System checks company reminder configuration (`company_settings`).
  4. System verifies customer WhatsApp information.
  5. System creates a reminder record.
  6. The WhatsApp message is sent.
  7. The sending result is recorded.
- **Idempotency & Webhooks:**
  - Automatic reminders must be idempotent so duplicate scheduler executions do not create duplicate reminders.
  - WhatsApp delivery status should be updated through provider webhook events when available.
- **Company Reminder Settings (`company_settings`):**
  - `automatic_reminders_enabled`
  - `reminder_days_before`
  - `reminder_days_after`
  - `max_reminders_per_installment`
  - `minimum_reminder_interval_days`

---

## 4. Financial Calculations & Status Derivation

All financial calculations must be performed exclusively by the backend.

### 4.1 Sale Total

```text
Subtotal = Quantity × Unit Price

Sale Total = Sum of Sale Items - Discount
```

### 4.2 Installment Balance

```text
Outstanding Balance = Installment Amount - Sum of Confirmed Payments
```

### 4.3 Sale Financial Status

| Status | Condition |
|---|---|
| `UNPAID` | No confirmed payments |
| `PARTIALLY_PAID` | Some amount received |
| `PAID` | All installments settled |
| `OVERDUE` | Outstanding balance with overdue installments |
| `CANCELLED` | Sale cancelled |

**Evaluation Priority (highest to lowest):**
1. `CANCELLED`
2. `PAID`
3. `OVERDUE`
4. `PARTIALLY_PAID`
5. `UNPAID`

### 4.4 Core Financial Rules

1. Payments cannot exceed the sale/reservation total outstanding balance. Customer credit balances are completely removed and overpayments are always rejected (`409 Conflict`).
2. When a payment exceeds the current installment balance (within total outstanding balance), the user must explicitly choose `PROGRESSIVE` (chronological next installments) or `REGRESSIVE` (final installments backwards).
3. When a payment is partial, the actual recorded payment amount is always preserved and the user may choose `KEEP_ON_INSTALLMENT`, `NEXT_INSTALLMENT`, or `FINAL_INSTALLMENTS` (reverse chronological equal-cents split).
4. Invariant strictly enforced: `Total Sale Amount = Total Recorded Payments + Total Outstanding Balance`.
2. Partial payments are allowed.
3. Each payment on an installment can use a different payment method.
4. Cancelled payments must not contribute to settled balances.
5. Financial history must be preserved at all times.
6. Financial status must be derived from underlying records rather than manually edited.

---

## 5. Financial Data Integrity & Concurrency

### 5.1 Transactional Payment Registration

Payment registration must execute inside a database transaction following these steps:

1. Lock or otherwise safely serialize access to the installment.
2. Calculate the current outstanding balance.
3. Validate the incoming payment (e.g., does not exceed outstanding balance).
4. Register the payment.
5. Commit the transaction.

This prevents concurrent requests from overpaying the same installment.

### 5.2 Immutability & Audit Trail

- Financial records must never be silently overwritten or physically deleted.
- Corrections must be represented by cancellation, reversal, or refund operations with an audit trail.

---

## 6. Main Business Workflows

### 6.1 Register a Sale

```text
START
  │
  ▼
Select Customer
  │
  ▼
Add Products
  │
  ▼
Validate Stock
  │
  ▼
Calculate Sale Total
  │
  ▼
Define Installments
  │
  ▼
Create Sale and Sale Items
  │
  ▼
Deduct Inventory
  │
  ▼
Register Stock Movements
  │
  ▼
COMMIT TRANSACTION
  │
  ▼
END
```

All operations must execute within a single database transaction. If any operation fails (such as insufficient stock), the entire transaction must roll back.

### 6.2 Register a Payment

```text
START
  │
  ▼
Select Installment
  │
  ▼
Enter Payment Amount
  │
  ▼
Select Payment Method
  │
  ▼
Validate Outstanding Balance
  │
  ▼
Register Payment
  │
  ▼
Recalculate Financial Status
  │
  ▼
COMMIT TRANSACTION
  │
  ▼
END
```

### 6.3 Send a Reminder

```text
START
  │
  ▼
Identify Eligible Installment
  │
  ▼
Retrieve Customer Information
  │
  ▼
Prepare Message
  │
  ▼
Select Attachments
  │
  ▼
Send WhatsApp Message
  │
  ▼
Record Sending Result
  │
  ▼
END
```

---

## 7. Critical Business Invariants & Verification

### Unit Test Targets

- Sale calculations
- Installment calculations
- Partial payment validation
- Payment status calculations
- Inventory calculations
- Reminder eligibility

### Critical Scenarios (Must Never Break)

1. Company A cannot access Company B customers.
2. A company cannot sell more products than available stock.
3. Two concurrent sales cannot oversell the same stock.
4. A partial payment must update the outstanding balance correctly.
5. A cancelled payment must not count toward the settled amount.
6. A paid installment must not receive automatic overdue reminders.
7. Cancelling a sale must restore stock correctly.
8. Duplicate scheduler executions must not create duplicate automatic reminders.

---

## Related Documentation

- [Project Overview & Architecture (README.md)](../README.md)
- [Database Architecture](./DATABASE.md)
- [REST API Specification](./API.md)
- [Development Roadmap](./ROADMAP.md)
