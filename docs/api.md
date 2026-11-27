# API Guidelines

## 1. API conventions

Base path:

``` text
/api/v1
```

Use REST-style resources, JSON request/response bodies, consistent HTTP
status codes, pagination and server-side validation.

All protected endpoints require authentication and authorization. The
backend is the authority for business rules and monetary calculations.

## 2. Suggested endpoints

### Authentication

``` http
POST /api/v1/auth/login
POST /api/v1/auth/refresh
POST /api/v1/auth/logout
```

`POST /api/v1/auth/login` accepts `email` and `password`, and returns a
short-lived HS256 bearer access token, a refresh token, and the authenticated
user's public identity, including its assigned roles. Send the access token as
`Authorization: Bearer <accessToken>`. Access tokens expire after 15 minutes by
default.

`POST /api/v1/auth/refresh` accepts the current `refreshToken` and returns a
new token pair. Each refresh token is single-use; the previous token is
invalidated when rotated. `POST /api/v1/auth/logout` accepts the current
`refreshToken` and revokes it. Invalid login and refresh credentials return
`401 Unauthorized` with the same generic message. Passwords are stored using
Argon2id and refresh tokens are stored only as SHA-256 hashes.
Access tokens are also rejected immediately after their refresh-token session
is revoked.
Each authentication POST endpoint allows 10 requests per minute per source IP
by default; excess requests return `429 Too Many Requests` with a `Retry-After`
header. Configure `APP_AUTH_RATE_LIMIT_REQUESTS_PER_MINUTE` to change the limit.

Configure `APP_AUTH_JWT_SECRET` with a Base64-encoded random secret of at
least 32 bytes. `APP_AUTH_JWT_ISSUER`, `APP_AUTH_ACCESS_TOKEN_TTL`, and
`APP_AUTH_REFRESH_TOKEN_TTL` optionally override the issuer and token
lifetimes (ISO-8601 durations; defaults are `financial-system`, `PT15M`, and
`P30D` respectively).

### Company and users

``` http
GET  /api/v1/company
PUT  /api/v1/company
GET  /api/v1/users
POST /api/v1/users
PUT  /api/v1/users/{id}
POST /api/v1/users/{id}/activate
POST /api/v1/users/{id}/deactivate
```

Company settings contain `legalName`, `displayName`, an uppercase
three-letter `currency` code, an IANA `timezone`, and optional
`contactEmail`, `contactPhone`, and `contactAddress` fields. `GET`
returns `404 Not Found` until the initial settings have been saved.
`PUT` creates or replaces the singleton company settings record and is
administrator-only; `GET` requires authentication. The initial currency
and timezone values should be configured as `BRL` and
`America/Sao_Paulo`.

User activation and deactivation are administrator-only. Deactivation
blocks new logins, revokes all refresh-token sessions, and immediately
invalidates access tokens from those sessions. Reactivation allows the
user to log in again but does not restore revoked sessions.

Successful and failed login, successful logout, company-settings
updates, user activation/deactivation, and account creation/update/
deletion are persisted as audit events. Events include the actor when
known, action, resource type/ID, and timestamp; credentials, tokens,
request bodies, and personal-data payloads are excluded.

The implemented roles are `ADMINISTRATOR`, `CUSTOMER`, and `SUPERUSER`.
Administrators and superusers can manage all accounts, customers, and
users, and update company settings. Customers can read only their own
accounts; they cannot create, update, or delete accounts, manage
customers or users, or update company settings. Other authenticated
endpoints remain protected by default.

### Customers

``` http
GET    /api/v1/customers
POST   /api/v1/customers
GET    /api/v1/customers/{id}
PUT    /api/v1/customers/{id}
DELETE /api/v1/customers/{id}
GET    /api/v1/customers/{id}/history
GET    /api/v1/customers/{id}/statement
```

For financial and historical records, deletion should normally mean
deactivation, not physical deletion.

Customer request and response fields are `colaborador`, `numeroContato`,
`cpf`, `rg`, `emailGoogleDrive`, `cep`, `rua`, `numeroEndereco`,
`bairro`, `cidade`, and `uf` (all required), plus optional `complemento`,
`ctf`, and `criatorio` (a UUID reference). CPF is validated and unique;
formatted or unformatted CPF values are accepted and stored as 11 digits.
Telephone numbers must use a supported Brazilian format, CEP accepts
`XXXXX-XXX` or eight digits and is returned as `XXXXX-XXX`, and UF must
be a Brazilian state abbreviation. `emailGoogleDrive` must be a valid
email address; Gmail is preferred but not required. A Criatório entity
does not yet exist, so `criatorio` is stored as an optional UUID without
a foreign-key relationship.

`DELETE /api/v1/customers/{id}` deactivates the customer (`active =
false`) while preserving the record for historical transactions.
`GET /api/v1/customers` supports `search` (case-insensitive substring
match on `colaborador`, `cpf`, or `emailGoogleDrive`), an `active`
boolean filter, and sorting by `colaborador`, `cpf`, `emailGoogleDrive`,
`createdAt`, or `updatedAt` (default: `createdAt,desc`). Existing rows
retain their previous document, contact, and address values in legacy
database columns; old documents are not assumed to be valid CPFs.
Details that cannot be inferred from those values remain unset and must
be provided when editing the record.

### Suppliers

``` http
GET    /api/v1/suppliers
POST   /api/v1/suppliers
GET    /api/v1/suppliers/{id}
PUT    /api/v1/suppliers/{id}
DELETE /api/v1/suppliers/{id}
```

Supplier management is restricted to administrators and superusers.
`legalName` is required; `tradeName`, `taxDocument`, `contactName`,
`email`, `phone`, `cep`, `street`, `addressNumber`, `complement`,
`neighborhood`, `city`, `state`, `bankName`, `bankBranch`, `bankAccount`,
`pixKey`, `preferredPaymentMethod`, `defaultPaymentTermDays`, and `notes`
are optional. Preferred payment method is one of `PIX`, `BANK_TRANSFER`,
`BOLETO`, `CASH`, or `OTHER`; default payment term is 0–365 days. CPF and
numeric or alphanumeric CNPJ documents are validated, normalized to
uppercase digits/letters without punctuation, and unique when provided.
CEP accepts `XXXXX-XXX` or eight digits and is returned as `XXXXX-XXX`;
state must be a Brazilian state abbreviation. `DELETE` deactivates the
supplier while preserving the record. Listing supports a case-insensitive
substring search across legal/trade name, document, contact name, and
email, an `active` boolean filter, pagination, and sorting by `legalName`,
`tradeName`, `taxDocument`, `createdAt`, or `updatedAt` (default:
`createdAt,desc`).

### Products and inventory

``` http
GET    /api/v1/products
POST   /api/v1/products
GET    /api/v1/products/{id}
PUT    /api/v1/products/{id}
DELETE /api/v1/products/{id}
GET    /api/v1/products/{id}/movements
POST   /api/v1/products/{id}/movements
POST   /api/v1/products/invoice-lines
GET    /api/v1/products/{id}/invoice-lines
```

Product and service records share the catalog API and are distinguished by
`kind` (`PRODUCT` or `SERVICE`). Administrators and superusers may manage
catalog records and inventory; other roles cannot access these endpoints.
Create/update requests use `description` as provided, without trimming, so
the original text is retained. `code`, `ncm`, `cstCsosn`, and `cfop` are
strings and preserve leading zeros. Unavailable and non-applicable fields
are `null`.

Product fields are `code`, `description`, `ncm`, `cstCsosn`, `cfop`,
`unit`, `quantity`, `unitPrice`, `totalPrice`, `discount`, `icmsBase`,
`icmsValue`, and `ipiValue`. Service fields are `code`, `description`,
`unit`, `unitPrice`, `totalPrice`, `discount`, `issqnBase`, and
`issqnValue`. Product `quantity` is its stock balance; service quantities
belong to invoice/service lines (`invoice_line_items`).
Prices, discounts, tax bases/values, stock quantities, and
movement deltas are decimal strings in API requests and responses, with up
to four fractional digits; the database stores them as `NUMERIC(19, 4)`.
Amounts on `products` are catalog defaults, while `POST /api/v1/products/invoice-lines`
imports a batch of structured product and service invoice lines (including
service `quantity`, applicable tax fields, and verbatim invoice `description`),
creating each catalog item and persisting its extracted `invoice_line_items`
record in one transaction. Raw XML/PDF invoice parsers remain deferred.

On create, a product's optional `quantity` is its initial stock; a positive
initial balance also creates an `Initial stock` movement. Service quantities
and product-only/service-only tax fields must be omitted or null. An item's
kind cannot be changed after creation. On update, stock cannot be changed
through `quantity`; use the movement endpoint instead. Movement requests
contain a non-zero `quantityDelta` (positive or negative) and a required
`reason`. The current stock and movement history are updated atomically;
the update is serialized per product, and a movement that would make stock
negative is rejected. Each movement records its actor and occurrence time.
The movements endpoint returns a paginated history, newest first. Product
deletion deactivates the record so its movement history remains available.

Product listing supports case-insensitive substring `search` on code or
description, `kind` and `active` filters, and pagination. Sorting is
available by `code`, `description`, `kind`, `createdAt`, and `updatedAt`
(default: `createdAt,desc`).

### Sales and payments

``` http
GET  /api/v1/sales
POST /api/v1/sales
GET  /api/v1/sales/{id}
POST /api/v1/sales/{id}/confirm
POST /api/v1/sales/{id}/cancel
POST /api/v1/sales/{id}/payments
GET  /api/v1/sales/{id}/receivables
```

Sales endpoints are restricted to administrators and superusers.
`POST /api/v1/sales` validates an active `customerId` and one or more active catalog `items` (`productId`, positive `quantity`, optional `unitPrice` falling back to the catalog price, and optional line `discount`). All monetary totals (`grossAmount`, `netAmount`, `subtotalAmount`, `itemDiscountTotal`, `saleDiscount`, `additionalCharges`, and `totalAmount`) are calculated on the backend with exact `BigDecimal` arithmetic (`NUMERIC(19, 2)`). When `confirmImmediately` is `true` (default), the sale is confirmed in the same database transaction: physical product stock is locked and decremented with an `INVENTORY_MOVEMENT` record, and one or more `accounts_receivable` installments are generated from either the schedule rules (`installmentCount`, `firstDueDate`, `installmentIntervalDays`) or explicit `installments`. When `confirmImmediately` is `false`, a `DRAFT` sale and its planned installment schedule are saved without deducting stock or creating receivables until `POST /api/v1/sales/{id}/confirm` is called.

`POST /api/v1/sales/{id}/payments` records an incoming `RECEIPT` payment (`amount`, `paymentDate`, `method`, optional `reference`, and optional `receivableId`) and allocates it to the specified installment or across open installments in due-date order. Partial payments reduce `outstandingAmount` while preserving the full allocation history. Overpayments are rejected with `422 Unprocessable Entity`.

`POST /api/v1/sales/{id}/cancel` requires a `reason` and cancels a `DRAFT` or unpaid `PENDING` sale (cancelling open receivables and restoring physical product stock with compensating inventory movements). Sales with allocated payments or write-offs cannot be cancelled directly.

### Finance

``` http
GET  /api/v1/finance/dashboard
GET  /api/v1/finance/cash-flow
GET  /api/v1/finance/receivables
GET  /api/v1/finance/receivables/{id}
POST /api/v1/finance/receivables/{id}/payments
POST /api/v1/finance/receivables/{id}/cancel
POST /api/v1/finance/receivables/{id}/write-off
GET  /api/v1/finance/expense-categories
POST /api/v1/finance/expense-categories
PUT  /api/v1/finance/expense-categories/{id}
DELETE /api/v1/finance/expense-categories/{id}
GET  /api/v1/finance/expenses
POST /api/v1/finance/expenses
GET  /api/v1/finance/expenses/{id}
POST /api/v1/finance/expenses/{id}/cancel
GET  /api/v1/finance/expenses/{id}/attachments
POST /api/v1/finance/expenses/{id}/attachments
GET  /api/v1/finance/expenses/{id}/attachments/{attachmentId}/download
DELETE /api/v1/finance/expenses/{id}/attachments/{attachmentId}
GET  /api/v1/finance/payables
GET  /api/v1/finance/payables/{id}
POST /api/v1/finance/payables/{id}/payments
POST /api/v1/finance/payables/{id}/cancel
GET  /api/v1/finance/cash-accounts
POST /api/v1/finance/cash-accounts
PUT  /api/v1/finance/cash-accounts/{id}
DELETE /api/v1/finance/cash-accounts/{id}
GET  /api/v1/finance/payments
GET  /api/v1/finance/payments/{id}
POST /api/v1/finance/payments
POST /api/v1/finance/payments/{id}/reverse
POST /api/v1/finance/payments/{id}/refund
GET  /api/v1/finance/reconciliation
```

`GET /api/v1/finance/receivables` supports `search` (customer name or CPF), `customerId`, `saleId`, `status` (`OPEN`, `PARTIALLY_PAID`, `PAID`, `OVERDUE`, `CANCELLED`, `WRITTEN_OFF`), `dueFrom`, `dueTo`, pagination, and sorting. `OVERDUE` is derived dynamically when `dueDate` is before the current date in `America/Sao_Paulo` and `outstandingAmount > 0`. `POST /api/v1/finance/receivables/{id}/payments` records a full or partial payment against the installment. `POST /api/v1/finance/receivables/{id}/write-off` records an explicit `write_offs` event with `is_write_off = true` and a required `reason`, closing the remaining balance as `WRITTEN_OFF`. `POST /api/v1/finance/receivables/{id}/cancel` cancels an unpaid open installment with a required `reason`.

`POST /api/v1/finance/expenses` records an expense linked to an active `categoryId` and active `supplierId`, with `description`, exact `BigDecimal` `amount`, `issueDate`, `dueDate`, and optional recurrence settings (`recurring`, `recurrenceInterval` in `WEEKLY`/`BIWEEKLY`/`MONTHLY`/`QUARTERLY`/`YEARLY`, `recurrenceOccurrences` 2–60). In one transaction, it creates the expense and its linked `accounts_payable` record(s) (`OPEN`). `POST /api/v1/finance/expenses/{id}/cancel` requires a `reason` and cancels unpaid expenses and their open payables while preserving full history. Expense attachments (`POST/GET/DELETE /api/v1/finance/expenses/{id}/attachments`) enforce authentication and `ADMINISTRATOR`/`SUPERUSER` roles, validate MIME type allowlist (PDF, PNG, JPEG, WEBP, CSV, XLSX), file extension, magic bytes, and size limits (5 MB default), sanitize filenames, and serve downloads with `Content-Disposition: attachment` and `X-Content-Type-Options: nosniff`.

`GET /api/v1/finance/payables` supports `search`, `supplierId`, `expenseId`, `categoryId`, `status` (`OPEN`, `PARTIALLY_PAID`, `PAID`, `OVERDUE`, `CANCELLED`, `WRITTEN_OFF`), `dueFrom`, `dueTo`, pagination, and sorting, with `OVERDUE` derived dynamically in `America/Sao_Paulo`. `POST /api/v1/finance/payables/{id}/payments` locks the payable row, records a `DISBURSEMENT` payment and allocation, updates `allocatedAmount`/`outstandingAmount`/`status`, and rejects overpayments with `422 Unprocessable Entity`. `POST /api/v1/finance/payables/{id}/cancel` cancels an unpaid open payable with a required `reason`.

`POST /api/v1/finance/payments` posts an atomic, idempotent (`Idempotency-Key` header or `idempotencyKey` body field) `RECEIPT` or `DISBURSEMENT` payment allocated across one or more receivables or payables, optionally linked to an active `cashAccountId` (`/api/v1/finance/cash-accounts`, channel types `CASH_BOX`, `BANK_ACCOUNT`, `PIX_ACCOUNT`, `CARD_CLEARING`, `OTHER`). Obligations are locked in deterministic UUID order with `PESSIMISTIC_WRITE` so concurrent attempts cannot overpay. `POST /api/v1/finance/payments/{id}/reverse` marks the original payment `REVERSED` with reason, actor, timestamp, and `PAYMENT_REVERSED` audit event, creates a linked compensating payment, and restores affected receivable/payable balances. `POST /api/v1/finance/payments/{id}/refund` records an explicit `isRefund = true` disbursement linked to a posted receipt without exceeding the remaining refundable amount.

`GET /api/v1/finance/cash-flow` returns a cash-basis summary (`accountingBasis = CASH_BASIS`, `dateField = paymentDate`) computing `totalInflows`, `totalOutflows`, `totalRefunds`, `netCashMovement`, and breakdowns by payment method, cash account, and date from posted non-reversed payments and refunds. `GET /api/v1/finance/reconciliation` reconciles all receivable and payable balances against their `POSTED` payment allocations and reports any discrepancies.

### Negotiations

``` http
GET  /api/v1/negotiations
POST /api/v1/negotiations
GET  /api/v1/negotiations/{id}
PUT  /api/v1/negotiations/{id}
POST /api/v1/negotiations/{id}/notes
POST /api/v1/negotiations/{id}/attachments
POST /api/v1/negotiations/{id}/convert-to-sale
```

### Payroll

``` http
GET  /api/v1/payroll/employees
POST /api/v1/payroll/employees
PUT  /api/v1/payroll/employees/{id}
GET  /api/v1/payroll/payslips
POST /api/v1/payroll/payslips
GET  /api/v1/payroll/payslips/{id}
GET  /api/v1/payroll/payslips/{id}/pdf
```

### Notifications

``` http
GET  /api/v1/notifications
GET  /api/v1/notifications/history
POST /api/v1/notifications/send
POST /api/v1/notifications/{id}/retry
GET  /api/v1/notification-templates
PUT  /api/v1/notification-templates/{id}
```

### Reports

``` http
GET /api/v1/reports/sales
GET /api/v1/reports/income
GET /api/v1/reports/expenses
GET /api/v1/reports/cash-flow
GET /api/v1/reports/receivables
GET /api/v1/reports/payables
GET /api/v1/reports/negotiations
```

Use query parameters for filters, sorting and pagination. Define export
endpoints or an explicit `format` parameter for PDF, XLSX and CSV.

### Pagination, sorting, and filtering

Collection endpoints use zero-based `page` and `size` query parameters.
The default size is 20 and the maximum is 100. Sort by repeating the
`sort` parameter as `sort=property,direction`, where direction is `asc`
or `desc`; each endpoint must document its supported properties and
defaults. For example:

```http
GET /api/v1/accounts?page=0&size=20&sort=createdAt,desc&accountNumber=123
```

List responses use the same envelope:

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

Filters are optional named query parameters, applied server-side. Ignore
blank filters and document each filter's matching behavior. Account
search matches `accountNumber` case-insensitively by substring.
The accounts collection supports sorting by `accountNumber`, `balance`,
or `createdAt` (default: `createdAt,desc`); unsupported sort properties
return `400 Bad Request`.

## 3. Response conventions

Use a consistent error structure, for example:

``` json
{
  "timestamp": "2026-01-01T12:00:00Z",
  "status": 400,
  "code": "VALIDATION_ERROR",
  "message": "The request contains invalid data.",
  "fieldErrors": {
    "amount": "Amount must be greater than zero."
  },
  "path": "/api/v1/payments"
}
```

Do not expose stack traces, SQL details, secrets or internal
implementation data in API errors.

For list endpoints, use a consistent pagination envelope:

``` json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

## 4. Financial API rules

-   Accept decimal monetary values as JSON numbers only if precision
    handling is explicitly controlled; decimal strings are often safer
    across JavaScript clients.
-   Recalculate totals on the backend.
-   Validate currency and rounding rules.
-   Use database transactions for multi-record financial operations.
-   Use idempotency keys for payment creation and other retryable
    operations.
-   Never trust a frontend-provided balance or payment status.
-   Return the persisted result after a successful operation.

## 5. Documentation and testing

OpenAPI is generated with Springdoc. The specification is available at
`/v3/api-docs` and Swagger UI at `/swagger-ui.html`. Add integration tests
for authorization, validation, state transitions, partial payments,
duplicate submissions, refunds and cancellation workflows.

The endpoint list is a proposed contract. Final request and response
DTOs must be documented before frontend integration.
