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

- [x] Create customers table.
- [x] Implement customer CRUD.
- [x] Create products table.
- [x] Implement product CRUD.
- [x] Implement stock movements.
- [x] Implement inventory validation.

### Phase 3 — Sales Management

- [x] Create sales table.
- [x] Create sale items table.
- [x] Implement sale creation.
- [x] Implement sale calculations.
- [x] Implement installment generation.
- [x] Implement automatic stock deduction.
- [x] Implement sale cancellation.

### Phase 4 — Financial Management

- [x] Create installments table.
- [x] Create payments table.
- [x] Implement payment registration.
- [x] Implement partial payments.
- [x] Implement payment methods.
- [x] Implement outstanding balance calculations.
- [x] Implement financial status calculations.
- [x] Implement payment cancellation and refunds.

### Phase 5 — Reminders

# Phase 5 — Reminders & WhatsApp Integration

## Overview

Implement a complete reminder and notification module that allows companies to communicate with their customers about outstanding payments, upcoming due dates, and other financial activities.

The module must support manual and automatic reminders, scheduling, file attachments, notification history, and WhatsApp integration.

The architecture must support multiple companies, ensuring that each company manages its own reminders, customers, and WhatsApp Business integration.

### Main Objectives

- Allow companies to create and manage customer reminders.
- Automatically generate reminders based on outstanding payments.
- Schedule notifications for specific dates and times.
- Support PDF and image attachments.
- Integrate with WhatsApp Cloud API.
- Track notification delivery status.
- Maintain a complete history of reminder activities.
- Support multiple notification providers through an extensible architecture.

---

# Phase 5.1 — Reminder Core

**Objective:** Implement the reminder management system independently of external messaging providers.

### Database

- [x] Create `reminders` table.
- [x] Create `reminder_attachments` table.
- [x] Define relationships between reminders, companies, and customers.
- [x] Define relationships between reminders and financial transactions.
- [x] Implement database migrations using Flyway.
- [x] Add appropriate indexes and foreign keys.
- [x] Ensure company-level data isolation.

### Backend

- [x] Create Reminder entity.
- [x] Create ReminderAttachment entity.
- [x] Implement ReminderRepository.
- [x] Implement ReminderService.
- [x] Implement ReminderController.
- [x] Implement reminder DTOs and validation.
- [x] Implement reminder CRUD operations.
- [x] Implement manual reminder creation.
- [x] Implement automatic reminder generation based on outstanding payments.
- [x] Implement reminder scheduling.
- [x] Implement reminder cancellation.
- [x] Implement reminder status management.

### Frontend

- [ ] Create Reminders dashboard.
- [ ] Implement reminders listing with pagination.
- [ ] Implement reminder creation form.
- [ ] Implement customer selection.
- [ ] Implement attachment upload.
- [ ] Implement scheduled date and time selection.
- [ ] Implement reminder details.
- [ ] Implement reminder cancellation.
- [ ] Display reminder status.

### Business Rules

- A reminder must belong to a company.
- A reminder must be associated with a customer.
- A reminder may reference a financial transaction.
- A reminder may contain multiple attachments.
- A reminder can be scheduled or sent manually.
- Automatic reminders must not generate unnecessary duplicates.
- Cancelled reminders must not be processed.
- All dates and times must respect the company's configured timezone.

---

# Phase 5.2 — Notification Infrastructure

**Objective:** Create a provider-independent notification architecture that allows different messaging services to be integrated without modifying the reminder business logic.

### Architecture

- [x] Create `NotificationProvider` interface.
- [x] Create `NotificationRequest` DTO.
- [x] Create `NotificationResult` DTO.
- [x] Create `NotificationService`.
- [x] Create `reminder_deliveries` table.
- [x] Implement `MockNotificationProvider`.
- [x] Implement provider selection through application configuration.
- [x] Implement notification logging.
- [x] Implement delivery status management.

### Delivery Management

- [x] Record each notification delivery attempt.
- [x] Track provider response.
- [x] Track delivery timestamps.
- [x] Implement retry mechanism.
- [x] Implement configurable retry limits.
- [x] Handle provider errors.
- [x] Prevent duplicate notification processing.
- [x] Implement delivery history.

### Scheduling

- [x] Implement background notification processing.
- [x] Implement scheduled reminder execution.
- [x] Implement overdue reminder detection.
- [x] Implement automatic retry for temporary failures.
- [x] Ensure scheduled jobs are safe against concurrent execution.

### Notification Statuses

- `PENDING`
- `PROCESSING`
- `SENT`
- `DELIVERED`
- `READ`
- `FAILED`
- `CANCELLED`

**Important:** `SENT`, `DELIVERED`, and `READ` represent different events and must not be treated as interchangeable.

### Testing

- [x] Test mock notification delivery.
- [x] Test failed delivery scenarios.
- [x] Test retry mechanisms.
- [x] Test scheduled notifications.
- [x] Test duplicate processing prevention.
- [x] Test company-level data isolation.

---

# Phase 5.3 — WhatsApp Cloud API Integration

**Objective:** Integrate WhatsApp Cloud API as a notification provider, allowing each company to connect and manage its own WhatsApp Business account.

### Integration Architecture

- [x] Implement `WhatsAppCloudProvider`.
- [x] Implement `WhatsAppClient`.
- [x] Implement WhatsApp API configuration.
- [x] Implement WhatsApp message sending.
- [x] Implement text messages.
- [x] Implement document messages (PDF).
- [x] Implement image messages.
- [x] Implement API error handling.
- [x] Implement WhatsApp message ID tracking.

### Database

- [x] Create `whatsapp_integrations` table.
- [x] Create `webhook_events` table.
- [x] Store company-specific WhatsApp configuration.
- [x] Store WhatsApp Business Account ID (WABA ID).
- [x] Store Phone Number ID.
- [x] Store encrypted access tokens.
- [x] Store integration status.
- [x] Store webhook processing status.

### Company WhatsApp Configuration

- [x] Implement WhatsApp integration settings.
- [x] Implement connection status.
- [x] Implement integration validation.
- [x] Implement secure token management.
- [x] Ensure each company can manage its own WhatsApp integration.
- [x] Prevent companies from accessing other companies' credentials.

### Webhooks

- [x] Implement webhook verification endpoint.
- [x] Implement webhook event reception.
- [x] Implement webhook signature validation.
- [x] Process message status updates.
- [x] Handle sent, delivered, read, and failed events.
- [x] Implement idempotent webhook processing.
- [x] Associate incoming webhook events with the correct company and delivery.
- [x] Log webhook processing errors.

### WhatsApp Business Rules

- Use approved WhatsApp message templates when required, especially for business-initiated conversations outside the customer service window.
- Respect WhatsApp messaging policies.
- Store customer consent and opt-out information where applicable.
- Validate recipient phone numbers.
- Handle API rate limits.
- Never expose access tokens to the frontend.
- Never store sensitive credentials in application logs.

### Development Environment

Initially use Meta's WhatsApp test number and a development application.

- [ ] Configure Meta Developer application.
- [ ] Configure WhatsApp test number.
- [ ] Configure temporary access token.
- [ ] Configure webhook callback URL.
- [ ] Test text messages.
- [ ] Test PDF attachments.
- [ ] Test image attachments.
- [ ] Test webhook delivery updates.

Use `MockNotificationProvider` when Meta credentials are unavailable.

---

# Phase 5.4 — Meta Production Onboarding

**Objective:** Prepare the SaaS platform for production use, enabling companies to connect their own WhatsApp Business accounts.

### Meta Business Setup

- [ ] Establish the platform's business identity.
- [ ] Register an eligible Brazilian business entity.
- [ ] Create Meta Business Portfolio.
- [ ] Complete business verification.
- [ ] Configure Meta Developer application.
- [ ] Configure WhatsApp Cloud API.
- [ ] Complete Tech Provider onboarding requirements.
- [ ] Request required permissions.
- [ ] Complete App Review.
- [ ] Configure production webhook endpoints.

### Customer Onboarding

- [x] Implement WhatsApp Embedded Signup.
- [x] Allow companies to connect their WhatsApp Business accounts.
- [x] Associate WABA ID with the correct company.
- [x] Associate Phone Number ID with the correct company.
- [x] Securely store company-specific access credentials.
- [x] Implement integration disconnection.
- [x] Implement token and connection status monitoring.
- [x] Provide integration setup instructions.

### Production Readiness

- [x] Configure production environment variables.
- [x] Configure permanent access token management.
- [ ] Configure HTTPS webhook endpoints.
- [x] Implement credential encryption and rotation.
- [ ] Implement monitoring and alerting.
- [x] Implement API failure handling.
- [x] Implement delivery retry policies.
- [x] Validate multi-tenant isolation.
- [x] Test multiple companies using different WhatsApp accounts.
- [ ] Review WhatsApp Business Platform policies.
- [x] Perform end-to-end integration testing.

---

# Database Overview

The reminder module should initially include the following tables:

| Table | Responsibility |
|---|---|
| `reminders` | Stores reminder information and scheduling. |
| `reminder_attachments` | Stores attachment metadata and file references. |
| `reminder_deliveries` | Stores notification attempts and delivery statuses. |
| `whatsapp_integrations` | Stores company-specific WhatsApp configuration. |
| `webhook_events` | Stores received and processed webhook events. |

Additional tables may be introduced for customer messaging consent, notification templates, or other providers when necessary.

# Architectural Requirements

1. **Multi-tenancy:** All company-owned records must be isolated by company.
2. **Provider independence:** Reminder business logic must not depend directly on WhatsApp Cloud API.
3. **Security:** All credentials must be encrypted at rest and never exposed to the frontend.
4. **Reliability:** Notification processing must support retries and prevent duplicate sends.
5. **Traceability:** Every notification attempt must be recorded.
6. **Extensibility:** The architecture should support additional providers, such as email, in the future.
7. **Asynchronous processing:** Scheduled notifications must be processed in background jobs.
8. **Data integrity:** Reminder and delivery statuses must remain consistent with actual provider events.

# Definition of Done

Phase 5 is considered complete when:

- Companies can create manual reminders.
- The system can automatically generate payment reminders.
- Companies can schedule and cancel reminders.
- Reminders support PDF and image attachments.
- Notification processing works independently of WhatsApp.
- The mock provider can simulate successful and failed deliveries.
- WhatsApp Cloud API can send real notifications.
- Webhooks correctly update delivery statuses.
- Each company can connect its own WhatsApp Business account through the approved onboarding flow.
- Reminder and notification history is available.
- Multi-tenant security and integration reliability have been validated.

---

**Implementation Priority**

| Priority | Subphase | Dependency |
|---|---|---|
| 1 | Phase 5.1 — Reminder Core | Existing company, customer and financial modules |
| 2 | Phase 5.2 — Notification Infrastructure | Phase 5.1 |
| 3 | Phase 5.3 — WhatsApp Cloud API | Phase 5.2 and Meta development access |
| 4 | Phase 5.4 — Meta Production Onboarding | Business eligibility and Meta approval |

**Development Strategy:** Complete Phases 5.1 and 5.2 using a mock notification provider before depending on Meta registration, business verification, or production API access.

### Phase 6 — Dashboard and Reports

- [x] Total sales.
- [x] Total received payments.
- [x] Outstanding balances.
- [x] Overdue installments.
- [x] Monthly financial reports.
- [x] Customer financial history.
- [x] Inventory reports.

---

## 3. Database Migration Sequence (Flyway)

| Migration | Script | Target Phase |
|---|---|---|
| `V1` | `V1__create_system_admins_and_companies.sql` | Phase 1 — Foundation |
| `V2` | `V2__create_company_accounts.sql` | Phase 1 — Foundation |
| `V3` | `V3__create_customers.sql` | Phase 2 — Business Entities |
| `V4` | `V4__create_products.sql` | Phase 2 — Business Entities |
| `V5` | `V5__create_stock_movements.sql` | Phase 2 — Business Entities |
| `V6` | `V6__create_sales_and_sale_items.sql` | Phase 3 — Sales Management |
| `V7` | `V7__create_installments.sql` | Phase 4 — Financial Management |
| `V8` | `V8__create_payments.sql` | Phase 4 — Financial Management |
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
