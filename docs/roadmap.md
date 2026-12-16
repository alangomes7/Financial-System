# Development Roadmap & MVP Scope

> Source of truth: [README.md](../README.md)

## 1. Overview & Database-First Strategy

The **Financial System** is a multi-tenant SaaS modular monolith built with **Java 25 + Spring Boot**, **PostgreSQL**, **Flyway**, and **Next.js (TypeScript)**.

### Database-First Prerequisite Checklist

The database is the foundation of the application. Before implementing frontend functionality or extensive REST controllers, complete:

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

The initial implementation prioritizes **data consistency**, **tenant isolation**, and **reliable financial calculations** over unnecessary architectural complexity.

---

## 2. Development Phases

### Phase 1 — Foundation

- [x] Configure PostgreSQL.
- [x] Configure Flyway.
- [x] Create companies table.
- [x] Create system administrator accounts.
- [x] Create company accounts.
- [x] Implement authentication.
- [x] Implement tenant isolation.

### Phase 2 — Business Entities

- [ ] Create customers table.
- [ ] Implement customer CRUD.
- [ ] Create products table.
- [ ] Implement product CRUD.
- [ ] Implement stock movements.
- [ ] Implement inventory validation.

### Phase 3 — Sales Management

- [ ] Create sales table.
- [ ] Create sale items table.
- [ ] Implement sale creation.
- [ ] Implement sale calculations.
- [ ] Implement installment generation.
- [ ] Implement automatic stock deduction.
- [ ] Implement sale cancellation.

### Phase 4 — Financial Management

- [ ] Create installments table.
- [ ] Create payments table.
- [ ] Implement payment registration.
- [ ] Implement partial payments.
- [ ] Implement payment methods.
- [ ] Implement outstanding balance calculations.
- [ ] Implement financial status calculations.
- [ ] Implement payment cancellation and refunds.

### Phase 5 — Reminders

- [ ] Create reminders table.
- [ ] Create reminder attachments table.
- [ ] Implement manual reminders.
- [ ] Implement automatic reminders.
- [ ] Implement scheduling.
- [ ] Integrate WhatsApp Cloud API.
- [ ] Implement WhatsApp webhooks.
- [ ] Implement reminder history.

### Phase 6 — Dashboard and Reports

- [ ] Total sales.
- [ ] Total received payments.
- [ ] Outstanding balances.
- [ ] Overdue installments.
- [ ] Monthly financial reports.
- [ ] Customer financial history.
- [ ] Inventory reports.

---

## 3. Database Migration Sequence (Flyway)

| Migration | Script | Target Phase |
|---|---|---|
| `V1` | `V1__create_system_admins_and_companies.sql` | Phase 1 — Foundation |
| `V2` | `V2__create_company_accounts.sql` | Phase 1 — Foundation |
| `V3` | `V3__create_customers.sql` | Phase 2 — Business Entities |
| `V4` | `V4__create_products.sql` | Phase 2 — Business Entities |
| `V5` | `V5__create_sales_and_sale_items.sql` | Phase 3 — Sales Management |
| `V6` | `V6__create_installments.sql` | Phase 4 — Financial Management |
| `V7` | `V7__create_payments.sql` | Phase 4 — Financial Management |
| `V8` | `V8__create_stock_movements.sql` | Phase 2 — Business Entities |
| `V9` | `V9__create_reminders.sql` | Phase 5 — Reminders |
| `V10` | `V10__create_reminder_attachments.sql` | Phase 5 — Reminders |
| `V11` | `V11__create_company_settings.sql` | Phase 5 — Reminders |
| `V12` | `V12__add_indexes_and_constraints.sql` | Foundation / Cross-cutting |

---

## 4. MVP Scope

The first production-ready version includes:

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

---

## 5. Future Improvements (Out of Initial Scope)

The following features are explicitly deferred beyond the initial MVP:

- Multiple employees per company
- Advanced roles and permissions
- Multiple branches
- Multiple warehouses
- Supplier management
- Purchase orders
- Accounting integration
- Bank reconciliation
- Payment gateway integration
- Automatic payment collection
- Advanced financial analytics
- Customer-facing portal

---

## 6. Testing & Release Verification Criteria

### Unit Tests

- Sale calculations
- Installment calculations
- Partial payment validation
- Payment status calculations
- Inventory calculations
- Reminder eligibility

### Integration Tests (JUnit + PostgreSQL Testcontainers)

- Company registration
- Authentication
- Customer and product CRUD
- Sale creation and confirmation
- Automatic stock deduction
- Sale cancellation and stock restoration
- Payment registration
- Partial payment handling
- Reminder creation and sending
- Tenant isolation

### Critical Acceptance Scenarios

1. Company A cannot access Company B customers.
2. A company cannot sell more products than available stock.
3. Two concurrent sales cannot oversell the same stock.
4. A partial payment must update the outstanding balance correctly.
5. A cancelled payment must not count toward the settled amount.
6. A paid installment must not receive automatic overdue reminders.
7. Cancelling a sale must restore stock correctly.
8. Duplicate scheduler executions must not create duplicate automatic reminders.

---

## 7. Technology Stack & Architectural Decisions Summary

### Technology Stack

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

### Architectural Decisions Summary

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
| Monetary precision | `NUMERIC(12,2)` |
| Financial transactions | Transactional operations |
| Payment model | Multiple payments per installment |
| Payment methods | Per payment transaction |
| Inventory | Automatic stock deduction |
| Stock history | Stock movements |
| Reminders | Manual and automatic |
| Messaging | WhatsApp Cloud API |
| Backend structure | Domain-oriented modular packages |

---

## Related Documentation

- [Project Overview & Architecture (README.md)](../README.md)
- [Database Architecture](./DATABASE.md)
- [Business Rules](./BUSINESS_RULES.md)
- [REST API Specification](./API.md)
