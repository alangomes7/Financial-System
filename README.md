# Financial System

**Multi-tenant SaaS for Company, Sales, Inventory, and Financial Management**

## 1. Project Overview

Financial System is a multi-tenant SaaS application designed to help companies manage their customers, products, sales, inventory, payments, installments, and payment reminders.

The platform provides a centralized environment where each registered company can independently manage its business operations and financial information.

The system has two administrative concepts:

- **System Administrator:** Responsible for managing companies registered on the platform.
- **Company Account:** Responsible for managing the company's internal business operations.

Each company has exactly one login account in the initial version. Its business data must remain isolated from all other companies.

### Main Objectives

- Manage company registration and access.
- Register and manage customers.
- Manage products and inventory.
- Register sales containing multiple products.
- Generate payment installments.
- Register full and partial payments.
- Track outstanding balances and overdue payments.
- Send manual and automatic WhatsApp reminders.
- Provide financial summaries and reports.

---

## 2. Business Architecture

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

### 2.2 Multi-Tenant Architecture

The application follows a shared-database, shared-schema multi-tenant architecture.

All companies share the same PostgreSQL database, but their business records are logically isolated.

**Core rule:** Every company-owned entity must contain a `company_id` referencing its owner.

Examples:

- A customer belongs to one company.
- A product belongs to one company.
- A sale belongs to one company.
- An installment belongs to one company.
- A payment belongs to one company.
- A reminder belongs to one company.

The backend must never allow one company to access another company's records.

### 2.3 User and Authentication Model

The initial version supports two account types:

| Account | Responsibilities |
|---|---|
| System Administrator | Platform-level company management |
| Company Account | Company-level business management |

Business rules:

1. Each company must have exactly one company account.
2. A company account cannot access platform administration.
3. A company account can only access its own business data.
4. Company identification must come from the authenticated security context, not from frontend-supplied `company_id` values.
5. Employee accounts and multiple company users are outside the initial scope.

---

## 3. Technology Stack

| Layer | Technology |
|---|---|
| Frontend | Next.js |
| Frontend Language | TypeScript |
| Backend | Java 25 |
| Backend Framework | Spring Boot |
| Database | PostgreSQL |
| ORM | Spring Data JPA / Hibernate |
| Database Migrations | Flyway |
| Authentication | Spring Security + JWT |
| Validation | Jakarta Bean Validation |
| API Documentation | OpenAPI / Swagger |
| Testing | JUnit + Testcontainers |
| Build | Maven |
| Deployment | Docker |
| Messaging Integration | WhatsApp Cloud API |

### Architecture Pattern

The backend will follow a modular monolithic architecture.

Each business domain will have its own entities, repositories, services, controllers, and DTOs.

Microservices are not required for the initial scope.

---

# 4. Business Modules

## 4.1 Company Management

**Responsible actor:** System Administrator.

Companies are the tenants of the application.

### Responsibilities

- Register companies.
- Update company information.
- Activate and deactivate company accounts.
- View registered companies.
- Manage company registration information.

### Company Attributes

| Attribute | Type | Description |
|---|---|---|
| id | UUID | Internal primary key |
| tax_identifier | VARCHAR(14) | CPF or CNPJ |
| name | VARCHAR(150) | Company name |
| email | VARCHAR(150) | Contact email |
| phone | VARCHAR(20) | Contact phone |
| address | Structured fields | Company address |
| status | VARCHAR(20) | ACTIVE / INACTIVE |
| created_at | TIMESTAMPTZ | Registration date |
| updated_at | TIMESTAMPTZ | Last update |

CPF and CNPJ must be stored as strings and validated before registration.

The internal UUID is the primary key.

## 4.2 Company Account

Each registered company has exactly one login account.

### Attributes

| Attribute | Type |
|---|---|
| id | UUID |
| company_id | UUID |
| email | VARCHAR(150) |
| password_hash | VARCHAR(255) |
| enabled | BOOLEAN |
| last_login_at | TIMESTAMPTZ |
| created_at | TIMESTAMPTZ |
| updated_at | TIMESTAMPTZ |

Constraints:

- `company_id` must be unique.
- Account email must be globally unique.
- Passwords must be securely hashed.
- Account access must respect company activation status.

## 4.3 Customer Management

Each company maintains its own customer database.

### Responsibilities

- Register customers.
- Update customer information.
- Search customers.
- View customer purchase history.
- View customer financial information.
- View outstanding balances.
- View payment history.

### Customer Attributes

| Attribute | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| company_id | UUID | Owner company |
| cpf | VARCHAR(11) | Customer CPF |
| name | VARCHAR(150) | Customer name |
| photo | jpg | customer photo |
| whatsapp | VARCHAR(20) | WhatsApp number |
| postal_code | VARCHAR(8) | CEP |
| street | VARCHAR(150) | Street |
| number | VARCHAR(20) | Address number |
| complement | VARCHAR(100) | Additional information |
| neighborhood | VARCHAR(100) | Neighborhood |
| city | VARCHAR(100) | City |
| state | VARCHAR(2) | State |
| created_at | TIMESTAMPTZ | Registration date |
| updated_at | TIMESTAMPTZ | Last update |
| deleted_at | TIMESTAMPTZ | Soft deletion |

Business rules:

- A customer belongs to one company.
- CPF is not optional and should be validated.
- CPF must be unique within the company when provided.
- Customers can have multiple sales.
- Customer deletion must not remove financial history.

## 4.4 Product Management

Each company manages its own product catalog.

### Responsibilities

- Register products.
- Update products.
- Manage product prices.
- Track available quantities.
- View stock history.

### Product Attributes

| Attribute | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| company_id | UUID | Owner company |
| name | VARCHAR(150) | Product name |
| quantity | INTEGER | Available stock |
| price | NUMERIC(12,2) | Current unit price |
| created_at | TIMESTAMPTZ | Registration date |
| updated_at | TIMESTAMPTZ | Last update |
| deleted_at | TIMESTAMPTZ | Soft deletion |

Business rules:

- Quantity cannot be negative.
- Price cannot be negative.
- Products belong to one company.
- Product prices must be copied into sale items.
- Historical sales must not change when product information is updated.

## 4.5 Inventory Management

Inventory is automatically updated when a sale is confirmed.

The system must maintain:

1. Current product quantity.
2. Stock movement history.

### Stock Movements

| Attribute | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| company_id | UUID | Owner company |
| product_id | UUID | Associated product |
| sale_id | UUID | Related sale, nullable |
| movement_type | VARCHAR(30) | Movement classification |
| quantity_change | INTEGER | Positive or negative change |
| previous_quantity | INTEGER | Previous stock |
| new_quantity | INTEGER | Resulting stock |
| reason | VARCHAR(255) | Movement explanation |
| created_at | TIMESTAMPTZ | Movement date |

Movement types:

- SALE
- PURCHASE
- ADJUSTMENT
- RETURN
- CANCELLATION

Business rules:

- Confirming a sale automatically decreases stock.
- Insufficient stock must prevent sale confirmation.
- Stock must never become negative.
- Every stock change must create a movement record.
- Cancelling a sale restores the deducted stock.
- Stock updates must be transactional.

## 4.6 Sales Management

Sales represent commercial transactions between a company and its customers.

A sale can contain multiple products and generate one or multiple installments.

### Responsibilities

- Create sales.
- Select customers.
- Add products.
- Calculate totals.
- Apply discounts.
- Define payment conditions.
- Generate installments.
- View sales history.
- Cancel sales.

### Sales Attributes

| Attribute | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| company_id | UUID | Owner company |
| customer_id | UUID | Associated customer |
| sale_date | TIMESTAMPTZ | Sale date |
| total_amount | NUMERIC(12,2) | Sale total |
| discount_amount | NUMERIC(12,2) | Discount |
| notes | TEXT | Additional information |
| status | VARCHAR(20) | Financial/business status |
| created_at | TIMESTAMPTZ | Creation date |
| updated_at | TIMESTAMPTZ | Last update |
| cancelled_at | TIMESTAMPTZ | Cancellation date |

### Sale Items

A separate table is required because a sale can contain multiple products.

| Attribute | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| company_id | UUID | Owner company |
| sale_id | UUID | Associated sale |
| product_id | UUID | Associated product |
| product_name | VARCHAR(150) | Historical name |
| quantity | INTEGER | Quantity sold |
| unit_price | NUMERIC(12,2) | Historical unit price |
| subtotal | NUMERIC(12,2) | Quantity × unit price |

Business rules:

- A sale must belong to one customer.
- A sale can contain multiple sale items.
- Sale items preserve product name and price snapshots.
- The total must be calculated by the backend.
- Sale confirmation triggers stock deduction.
- Cancelling a confirmed sale restores stock.
- Cancelled sales must retain their historical records.

## 4.7 Installment Management

Installments represent the financial obligations generated by a sale.

A sale can generate one or multiple installments.

### Installment Attributes

| Attribute | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| company_id | UUID | Owner company |
| sale_id | UUID | Associated sale |
| installment_number | INTEGER | Installment sequence |
| amount | NUMERIC(12,2) | Original installment value |
| due_date | DATE | Payment deadline |
| created_at | TIMESTAMPTZ | Creation date |
| updated_at | TIMESTAMPTZ | Last update |

Constraint:

`UNIQUE (sale_id, installment_number)`

### Installment Status

The status must be calculated using the installment amount, confirmed payments, and due date.

| Status | Condition |
|---|---|
| PENDING | No payment received and not overdue |
| PARTIALLY_PAID | Some amount received |
| PAID | Fully settled |
| OVERDUE | Outstanding balance and due date passed |

An installment can remain partially paid while also being overdue in terms of its remaining balance. The system should expose this overdue condition separately when necessary.

## 4.8 Payment Management

Payments represent actual money received from customers.

One installment can receive multiple payments.

### Payment Attributes

| Attribute | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| company_id | UUID | Owner company |
| installment_id | UUID | Associated installment |
| amount | NUMERIC(12,2) | Received amount |
| payment_method | VARCHAR(30) | Payment method |
| payment_date | TIMESTAMPTZ | Payment date |
| status | VARCHAR(20) | Payment status |
| transaction_reference | VARCHAR(150) | External reference |
| notes | TEXT | Additional information |
| created_at | TIMESTAMPTZ | Registration date |

### Supported Payment Methods

- PIX
- CASH
- CREDIT_CARD
- DEBIT_CARD
- BANK_TRANSFER
- OTHER

### Payment Status

- CONFIRMED
- CANCELLED
- REFUNDED

Only confirmed payments contribute to the settled balance.

### Partial Payment Example

An installment has a value of R$300.

| Payment | Method | Amount |
|---|---|---:|
| Payment 1 | PIX | R$100 |
| Payment 2 | CASH | R$50 |
| Payment 3 | CREDIT_CARD | R$50 |
| **Total received** | | **R$200** |
| **Outstanding balance** | | **R$100** |

Calculation:

```text
Outstanding Balance =
Installment Amount - Confirmed Payments
```

The payment method belongs to each payment transaction, not to the sale or installment.

For the initial version, each payment belongs to exactly one installment.

## 4.9 Payment Reminders

The reminder module manages manual and automatic customer notifications.

### Responsibilities

- List upcoming payments.
- List overdue payments.
- Identify unpaid installments.
- Identify partially paid installments.
- Send manual WhatsApp reminders.
- Schedule automatic reminders.
- Maintain reminder history.
- Track sending results.

### Reminder Attributes

| Attribute | Type | Description |
|---|---|---|
| id | UUID | Primary key |
| company_id | UUID | Owner company |
| installment_id | UUID | Associated installment |
| channel | VARCHAR(20) | WHATSAPP |
| trigger_type | VARCHAR(20) | MANUAL / AUTOMATIC |
| status | VARCHAR(20) | Sending status |
| message | TEXT | Message content |
| scheduled_at | TIMESTAMPTZ | Scheduled time |
| sent_at | TIMESTAMPTZ | Actual sending time |
| external_message_id | VARCHAR(150) | WhatsApp message ID |
| error_message | TEXT | Sending error |
| created_at | TIMESTAMPTZ | Creation date |

### Reminder Status

- SCHEDULED
- PENDING
- PROCESSING
- SENT
- FAILED
- CANCELLED

### Manual Reminders

1. Company selects an installment.
2. System retrieves customer information.
3. System prepares a reminder message.
4. Company can edit the message.
5. Company can attach PDF documents or images.
6. Company confirms sending.
7. System records the sending result.

### Automatic Reminders

1. A scheduled backend job identifies eligible installments.
2. The system calculates outstanding balances.
3. The system checks reminder configuration.
4. The system verifies customer WhatsApp information.
5. The system creates a reminder record.
6. The WhatsApp message is sent.
7. The sending result is recorded.

Automatic reminders must be idempotent to prevent duplicate messages.

WhatsApp delivery status should be updated through provider webhook events when available.

### Reminder Attachments

A separate `reminder_attachments` table should store attachment metadata.

| Attribute | Type |
|---|---|
| id | UUID |
| reminder_id | UUID |
| file_name | VARCHAR(255) |
| file_url | TEXT |
| file_type | VARCHAR(100) |
| file_size | BIGINT |
| created_at | TIMESTAMPTZ |

Files should be stored in external object storage rather than directly in PostgreSQL.

## 4.10 Company Settings

Each company can configure its own reminder behavior and business preferences.

### Initial Settings

| Attribute | Type |
|---|---|
| id | UUID |
| company_id | UUID |
| automatic_reminders_enabled | BOOLEAN |
| reminder_days_before | INTEGER |
| reminder_days_after | INTEGER |
| max_reminders_per_installment | INTEGER |
| minimum_reminder_interval_days | INTEGER |
| created_at | TIMESTAMPTZ |
| updated_at | TIMESTAMPTZ |

---

# 5. Database Architecture

## 5.1 Main Tables

| Table | Responsibility |
|---|---|
| system_admins | Platform administrator accounts |
| companies | Registered companies |
| company_accounts | Company authentication |
| customers | Customer records |
| products | Product catalog |
| stock_movements | Inventory history |
| sales | Sales transactions |
| sale_items | Products included in sales |
| installments | Payment obligations |
| payments | Payments received |
| reminders | Reminder history |
| reminder_attachments | Reminder files |
| company_settings | Company preferences |

## 5.2 Entity Relationships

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

## 5.3 Database Design Rules

- Use UUID as the primary key for application entities.
- Use NUMERIC(12,2) for monetary values.
- Use TIMESTAMPTZ for timestamps.
- Use DATE for installment due dates.
- Use foreign keys to maintain referential integrity.
- Use composite foreign keys to enforce tenant ownership.
- Use indexes on frequently queried columns.
- Use database transactions for financial operations.
- Avoid physical deletion of financial records.

### Tenant Isolation

Every company-owned table must include `company_id`.

Composite foreign keys must prevent records from referencing entities belonging to another company.

Example:

```sql
ALTER TABLE customers
ADD CONSTRAINT uq_customer_company
UNIQUE (company_id, id);

ALTER TABLE sales
ADD CONSTRAINT fk_sale_customer_company
FOREIGN KEY (company_id, customer_id)
REFERENCES customers(company_id, id);
```

PostgreSQL Row-Level Security can be implemented as an additional security layer.

---

# 6. Financial Business Rules

## 6.1 Financial Calculations

All financial calculations must be performed by the backend.

### Sale Total

```text
Subtotal = Quantity × Unit Price

Sale Total = Sum of Sale Items - Discount
```

### Installment Balance

```text
Outstanding Balance =
Installment Amount - Sum of Confirmed Payments
```

### Sale Financial Status

| Status | Condition |
|---|---|
| UNPAID | No confirmed payments |
| PARTIALLY_PAID | Some amount received |
| PAID | All installments settled |
| OVERDUE | Outstanding balance with overdue installments |
| CANCELLED | Sale cancelled |

Priority:

1. CANCELLED
2. PAID
3. OVERDUE
4. PARTIALLY_PAID
5. UNPAID

### Important Rules

- Payments cannot exceed outstanding balances unless an explicit overpayment policy is introduced.
- Partial payments are allowed.
- Each payment can have a different payment method.
- Cancelled payments must not contribute to settled balances.
- Financial history must be preserved.
- Financial status must be derived from the underlying records.

## 6.2 Financial Data Integrity

Payment registration must be transactional.

The backend must:

1. Lock or otherwise safely serialize access to the installment.
2. Calculate the current outstanding balance.
3. Validate the incoming payment.
4. Register the payment.
5. Commit the transaction.

This prevents concurrent requests from overpaying the same installment.

Financial records must never be silently overwritten or physically deleted.

Corrections must be represented by cancellation, reversal, or refund operations with an audit trail.

---

# 7. Main Business Workflows

## 7.1 Register a Sale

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

All operations must execute within a database transaction.

If any operation fails, the transaction must roll back.

## 7.2 Register a Payment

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

## 7.3 Send a Reminder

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

# 8. Backend Architecture

## 8.1 Suggested Package Structure

```text
br.com.financial/
│
├── auth/
│
├── admin/
│
├── company/
│
├── customer/
│
├── product/
│
├── inventory/
│
├── sale/
│
├── installment/
│
├── payment/
│
├── reminder/
│
├── whatsapp/
│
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

Each business module should contain:

```text
module/
├── controller/
├── service/
├── repository/
├── entity/
├── dto/
└── mapper/
```

## 8.2 Development Principles

- Follow SOLID principles.
- Use DTOs for API communication.
- Keep business logic in service classes.
- Use repositories for data access.
- Use Bean Validation.
- Implement centralized exception handling.
- Use transactions for financial and inventory operations.
- Avoid exposing JPA entities directly through REST endpoints.
- Maintain clear domain boundaries.
- Use Flyway for schema evolution.

---

### Local Development & Developer Login

For local environment setup, default developer login credentials (`dev@financial.com` / `DevAdmin123!`), and details on the unified login redirect flow, see [docs/DEVELOPMENT.md](./docs/DEVELOPMENT.md).

---

# 9. REST API Scope

| Domain | Endpoint | Operation |
|---|---|---|
| Authentication | POST /api/auth/login | Unified login (Company Account & System Administrator) |
| Authentication | POST /api/admin/auth/login | Administrator-only login |
| Companies | /api/admin/companies | Company management |
| Customers | /api/customers | Customer CRUD |
| Products | /api/products | Product CRUD |
| Inventory | /api/inventory/movements | Stock history |
| Sales | /api/sales | Sales management |
| Installments | /api/installments | Installment queries |
| Payments | /api/payments | Payment management |
| Reminders | /api/reminders | Reminder management |
| Dashboard | /api/dashboard | Financial summaries |
| Settings | /api/settings | Company configuration |

### Important Business Actions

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

Sensitive financial operations should use explicit business actions rather than generic CRUD operations.

---

# 10. Database Migration Strategy

Flyway will manage database schema evolution.

Suggested migration sequence:

| Migration | Description |
|---|---|
| V1 | System administrators and companies |
| V2 | Company accounts |
| V3 | Customers |
| V4 | Products |
| V5 | Sales and sale items |
| V6 | Installments |
| V7 | Payments |
| V8 | Stock movements |
| V9 | Reminders |
| V10 | Reminder attachments |
| V11 | Company settings |
| V12 | Additional indexes and constraints |

Example:

```text
src/main/resources/db/migration/
│
├── V1__create_system_admins_and_companies.sql
├── V2__create_company_accounts.sql
├── V3__create_customers.sql
├── V4__create_products.sql
├── V5__create_sales_and_sale_items.sql
├── V6__create_installments.sql
├── V7__create_payments.sql
├── V8__create_stock_movements.sql
├── V9__create_reminders.sql
├── V10__create_reminder_attachments.sql
├── V11__create_company_settings.sql
└── V12__add_indexes_and_constraints.sql
```

Migrations must be incremental and must never silently modify historical financial data.

---

# 11. Security Requirements

Security is essential because the application stores financial and personal information.

### Authentication

- Spring Security.
- JWT authentication.
- Secure password hashing.
- Separate administrator and company authentication.
- Account activation and deactivation.
- Token expiration and secure refresh strategy.

### Authorization

- System administrators can access platform-level operations.
- Company accounts can access only their own business data.
- Company ownership must be validated on every relevant operation.
- `company_id` must come from the authenticated context.

### Data Protection

- HTTPS for all production communication.
- Sensitive credentials must be encrypted or securely hashed as appropriate.
- Never store plaintext passwords.
- Restrict access to personal information.
- Preserve audit trails for financial operations.
- Follow applicable LGPD requirements.

---

# 12. Testing Strategy

### Unit Tests

- Sale calculations.
- Installment calculations.
- Partial payment validation.
- Payment status calculations.
- Inventory calculations.
- Reminder eligibility.

### Integration Tests

- Company registration.
- Authentication.
- Customer and product CRUD.
- Sale creation and confirmation.
- Automatic stock deduction.
- Sale cancellation and stock restoration.
- Payment registration.
- Partial payment handling.
- Reminder creation and sending.
- Tenant isolation.

### Critical Scenarios

1. Company A cannot access Company B customers.
2. A company cannot sell more products than available stock.
3. Two concurrent sales cannot oversell the same stock.
4. A partial payment must update the outstanding balance correctly.
5. A cancelled payment must not count toward the settled amount.
6. A paid installment must not receive automatic overdue reminders.
7. Cancelling a sale must restore stock correctly.
8. Duplicate scheduler executions must not create duplicate automatic reminders.

Use PostgreSQL Testcontainers for integration testing.

---

# 13. Development Roadmap

## Phase 1 — Foundation

- [x] Configure PostgreSQL.
- [x] Configure Flyway.
- [x] Create companies table.
- [x] Create system administrator accounts.
- [x] Create company accounts.
- [x] Implement authentication.
- [x] Implement tenant isolation.

## Phase 2 — Business Entities

- [ ] Create customers table.
- [ ] Implement customer CRUD.
- [ ] Create products table.
- [ ] Implement product CRUD.
- [ ] Implement stock movements.
- [ ] Implement inventory validation.

## Phase 3 — Sales Management

- [ ] Create sales table.
- [ ] Create sale items table.
- [ ] Implement sale creation.
- [ ] Implement sale calculations.
- [ ] Implement installment generation.
- [ ] Implement automatic stock deduction.
- [ ] Implement sale cancellation.

## Phase 4 — Financial Management

- [ ] Create installments table.
- [ ] Create payments table.
- [ ] Implement payment registration.
- [ ] Implement partial payments.
- [ ] Implement payment methods.
- [ ] Implement outstanding balance calculations.
- [ ] Implement financial status calculations.
- [ ] Implement payment cancellation and refunds.

## Phase 5 — Reminders

- [ ] Create reminders table.
- [ ] Create reminder attachments table.
- [ ] Implement manual reminders.
- [ ] Implement automatic reminders.
- [ ] Implement scheduling.
- [ ] Integrate WhatsApp Cloud API.
- [ ] Implement WhatsApp webhooks.
- [ ] Implement reminder history.

## Phase 6 — Dashboard and Reports

- [ ] Total sales.
- [ ] Total received payments.
- [ ] Outstanding balances.
- [ ] Overdue installments.
- [ ] Monthly financial reports.
- [ ] Customer financial history.
- [ ] Inventory reports.

---

# 14. MVP Scope

The first production-ready version should include:

| Feature | Priority |
|---|---|
| System administrator | MVP |
| Company registration | MVP |
| One login account per company | MVP |
| Customer management | MVP |
| Product management | MVP |
| Inventory management | MVP |
| Automatic stock deduction | MVP |
| Sales with multiple products | MVP |
| Installment generation | MVP |
| Partial payments | MVP |
| Multiple payment methods | MVP |
| Manual reminders | MVP |
| Automatic reminders | MVP |
| WhatsApp integration | MVP |
| Financial dashboard | MVP |

### Future Improvements

The following features are outside the initial scope:

- Multiple employees per company.
- Advanced roles and permissions.
- Multiple branches.
- Multiple warehouses.
- Supplier management.
- Purchase orders.
- Accounting integration.
- Bank reconciliation.
- Payment gateway integration.
- Automatic payment collection.
- Advanced financial analytics.
- Customer-facing portal.

---

# 15. Architectural Decisions Summary

| Decision | Definition |
|---|---|
| Architecture | Modular monolith |
| Application type | Multi-tenant SaaS |
| Database | PostgreSQL |
| Tenant isolation | Shared database and schema |
| Primary keys | UUID |
| Company access | One account per company |
| Authentication | Spring Security + JWT |
| ORM | Spring Data JPA |
| Migrations | Flyway |
| Monetary precision | NUMERIC(12,2) |
| Financial transactions | Transactional operations |
| Payment model | Multiple payments per installment |
| Payment methods | Per payment transaction |
| Inventory | Automatic stock deduction |
| Stock history | Stock movements |
| Reminders | Manual and automatic |
| Messaging | WhatsApp Cloud API |
| Backend structure | Domain-oriented modular packages |

---

# 16. Final Development Guidelines

The database must be the foundation of the application.

Before implementing frontend functionality or extensive REST controllers, complete the following:

1. Finalize the Entity Relationship Diagram.
2. Define all database tables.
3. Define primary and foreign keys.
4. Define composite tenant constraints.
5. Define indexes and unique constraints.
6. Implement Flyway migrations.
7. Map entities using JPA.
8. Test the database relationships.
9. Implement tenant isolation.
10. Implement transactional financial operations.

**Important architectural principle:**

A sale is not a payment. An installment is not a payment. A stock quantity is not a stock movement. A reminder is not a payment status.

These concepts must remain separate in the database to preserve financial integrity, historical information, and future extensibility.

The initial implementation should prioritize data consistency, tenant isolation, and reliable financial calculations over unnecessary architectural complexity.

---

**Project:** Financial System  
**Architecture:** Multi-tenant Modular Monolith  
**Backend:** Java + Spring Boot  
**Database:** PostgreSQL  
**Frontend:** Next.js + TypeScript  
**Documentation:** Project Scope & Technical Architecture  
**Status:** Initial Architecture Defined
