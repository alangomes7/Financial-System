# REST API Reference

Complete REST API reference for the **Financial System** backend (**16 controllers**, **105 endpoint mappings**).

| Environment | Base URL |
| --- | --- |
| Local development / SaaS | `http://localhost:8080` *(configurable via `SERVER_PORT`)* |
| Desktop mode (`desktop` profile) | `http://127.0.0.1:<dynamic-port>` *(loopback only)* |

### Interactive OpenAPI & Health Endpoints

Configured in [`OpenApiConfig.java`](../../backend/src/main/java/br/com/financial/config/OpenApiConfig.java) with the `bearerAuth` JWT scheme:

- **Swagger UI:** `GET /swagger-ui.html` *(and `/swagger-ui/**`)* — public
- **OpenAPI 3 JSON:** `GET /v3/api-docs` — public
- **Health probe:** `GET /actuator/health` *(and `/actuator/health/**`)* — public
- **Application info:** `GET /actuator/info` — public

---

## 1. Authentication, Headers & Multi-Tenant Rules

- **Bearer JWT (`Authorization: Bearer <accessToken>`):** HS256 JWT issued by `POST /api/auth/login` (unified Company Account & System Admin login) or `POST /api/admin/auth/login` (System Admin only). Refresh tokens are exchanged via `/api/auth/refresh` or `/api/admin/auth/refresh`. Logout (`/api/auth/logout` or `/api/admin/auth/logout`) revokes token `jti` values and can safely be called even with an expired access token.
- **Roles:**
  - `ROLE_SYSTEM_ADMIN` — Platform-level company management (`/api/admin/**`).
  - `ROLE_COMPANY_ACCOUNT` — Tenant-scoped business operations (`/api/company/**`, `/api/customers/**`, `/api/products/**`, `/api/inventory/**`, `/api/reservations/**`, `/api/installments/**`, `/api/payments/**`, `/api/dashboard/**`, `/api/settings/**`, `/api/desktop/backups/**`).
- **Multi-tenant isolation:** `company_id` is always derived from the verified JWT principal (`TenantContext`), never from client request bodies or query parameters. Every `COMPANY_ACCOUNT` request re-validates that the account is enabled and the company status is `ACTIVE`.
- **Desktop local secret (`X-Desktop-Token`):** When running under the `desktop` profile with `APP_DESKTOP_API_TOKEN` configured, every request except `OPTIONS` preflight and `GET /actuator/health*` must include a matching `X-Desktop-Token` header.
- **Content types & caching:**
  - Standard requests/responses use `application/json`.
  - File uploads use `multipart/form-data` with part name `file` (servlet limits: `12MB` per file, `55MB` per request; app limits: `500 KB` default, `2 MB` company logo).
  - Binary downloads: company logos, customer photos, and PDF assets return `Cache-Control: max-age=300, private`; reservation PDFs return `application/pdf` attachment with `Cache-Control: no-store, must-revalidate`; PDF previews return inline `application/pdf` (`pdf-design-preview.pdf`); desktop backups return `application/zip` attachment.

---

## 2. Standard Error Format & HTTP Status Codes

All error responses follow [`ApiErrorResponse`](../../backend/src/main/java/br/com/financial/common/response/ApiErrorResponse.java) (`fieldErrors` is omitted when empty):

```json
{
  "timestamp": "2027-01-02T14:48:33.123Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/customers",
  "fieldErrors": [
    { "field": "documentNumber", "message": "must be a valid CPF or CNPJ" }
  ]
}
```

| Status | Meaning |
| --- | --- |
| `200 OK` | Request succeeded |
| `201 Created` | Resource created |
| `202 Accepted` | Asynchronous desktop shutdown accepted (`POST /api/desktop/shutdown`) |
| `204 No Content` | Succeeded with no response body |
| `400 Bad Request` | Validation error, malformed JSON/parameter, invalid multipart request, or business rule violation |
| `401 Unauthorized` | Missing, invalid, expired, or revoked JWT, or missing/invalid `X-Desktop-Token` |
| `403 Forbidden` | Insufficient role, cross-tenant ownership violation, or disabled desktop shutdown endpoint |
| `404 Not Found` | Resource or route not found |
| `409 Conflict` | Unique constraint violation, insufficient stock, optimistic locking conflict (`reservations.version`), or duplicate desktop setup initialization |
| `413 Content Too Large` | Uploaded file exceeds maximum allowed size |
| `500 Internal Server Error` | Unexpected server error |

---

## 3. Endpoint Reference

### 3.1 Authentication

#### [`AuthController.java`](../../backend/src/main/java/br/com/financial/auth/controller/AuthController.java) (`/api/auth`)

| Method | Path | Status | Access | Description |
| --- | --- | --- | --- | --- |
| `POST` | `/api/auth/login` | `200` | Public | Unified login for Company Account & System Admin |
| `POST` | `/api/auth/refresh` | `200` | Public | Refresh company access token |
| `GET` | `/api/auth/me` | `200` | `COMPANY_ACCOUNT` \| `SYSTEM_ADMIN` | Get current authenticated user info |
| `PUT` | `/api/auth/me/credentials` | `200` | `COMPANY_ACCOUNT` \| `SYSTEM_ADMIN` | Update own login email/password |
| `POST` | `/api/auth/change-password` | `204` | `COMPANY_ACCOUNT` | Change company account password |
| `POST` | `/api/auth/logout` | `204` | Public | Revoke access/refresh tokens (`Authorization` header + optional `{ refreshToken }`) |

#### [`AdminAuthController.java`](../../backend/src/main/java/br/com/financial/auth/controller/AdminAuthController.java) (`/api/admin/auth`)

| Method | Path | Status | Access | Description |
| --- | --- | --- | --- | --- |
| `POST` | `/api/admin/auth/login` | `200` | Public | System Administrator login |
| `POST` | `/api/admin/auth/refresh` | `200` | Public | Refresh System Administrator token |
| `POST` | `/api/admin/auth/change-password` | `204` | `SYSTEM_ADMIN` | Change admin password |
| `PUT` | `/api/admin/auth/credentials` | `200` | `SYSTEM_ADMIN` | Update admin credentials |
| `POST` | `/api/admin/auth/logout` | `204` | Public | Revoke admin tokens (`Authorization` header + optional `{ refreshToken }`) |

---

### 3.2 Platform Company Administration (`ROLE_SYSTEM_ADMIN`)

#### [`AdminCompanyController.java`](../../backend/src/main/java/br/com/financial/admin/controller/AdminCompanyController.java) (`/api/admin/companies`)

| Method | Path | Status | Query / Body | Description |
| --- | --- | --- | --- | --- |
| `POST` | `/api/admin/companies` | `201` | `CreateCompanyRequest` | Register company and its 1:1 login account |
| `GET` | `/api/admin/companies` | `200` | `status` (`ACTIVE` \| `INACTIVE`) | List registered companies |
| `GET` | `/api/admin/companies/{id}` | `200` | — | Get company by UUID |
| `PUT` | `/api/admin/companies/{id}` | `200` | `UpdateCompanyRequest` | Update company details |
| `PUT` | `/api/admin/companies/{id}/credentials` | `200` | `ResetCompanyCredentialsRequest` | Reset company account email/password |
| `POST` | `/api/admin/companies/{id}/activate` | `200` | — | Activate company |
| `POST` | `/api/admin/companies/{id}/deactivate` | `200` | — | Deactivate company |

---

### 3.3 Company Profile, Settings & PDF Design (`ROLE_COMPANY_ACCOUNT`)

#### [`CompanyProfileController.java`](../../backend/src/main/java/br/com/financial/company/controller/CompanyProfileController.java) (`/api/company`)

| Method | Path | Status | Content Type / Notes | Description |
| --- | --- | --- | --- | --- |
| `GET` | `/api/company/me` | `200` | JSON | Get authenticated company profile |
| `PUT` | `/api/company/me` | `200` | JSON (`UpdateCompanyRequest`) | Update company profile |
| `PUT` | `/api/company/me/credentials` | `200` | JSON (`UpdateOwnCredentialsRequest`) | Update login credentials |
| `POST` | `/api/company/me/change-password` | `204` | JSON (`ChangePasswordRequest`) | Change login password |
| `PUT` | `/api/company/me/branding` | `200` | JSON (`UpdateCompanyBrandingRequest`) | Update brand hex colors |
| `POST` | `/api/company/me/logo` | `200` | `multipart/form-data` (`file`) | Upload company logo |
| `GET` | `/api/company/me/logo` | `200` | Binary image (`max-age=300, private`) | Download company logo |
| `DELETE` | `/api/company/me/logo` | `200` | JSON | Remove company logo |

#### [`CompanySettingsController.java`](../../backend/src/main/java/br/com/financial/settings/controller/CompanySettingsController.java) (`/api/settings`)

| Method | Path | Status | Content Type / Notes | Description |
| --- | --- | --- | --- | --- |
| `GET` | `/api/settings` | `200` | JSON | Get company settings |
| `PUT` | `/api/settings` | `200` | JSON (`UpdateCompanySettingsRequest`) | Update company settings |
| `PUT` | `/api/settings/branding` | `200` | JSON (`UpdateCompanyBrandingRequest`) | Update brand hex colors |
| `POST` | `/api/settings/branding/logo` | `200` | `multipart/form-data` (`file`) | Upload company logo |
| `GET` | `/api/settings/branding/logo` | `200` | Binary image (`max-age=300, private`) | Download company logo |
| `DELETE` | `/api/settings/branding/logo` | `200` | JSON | Remove company logo |

#### [`CompanyPdfSettingsController.java`](../../backend/src/main/java/br/com/financial/pdf/design/CompanyPdfSettingsController.java) (`/api/settings/pdf-design`)

| Method | Path | Status | Content Type / Notes | Description |
| --- | --- | --- | --- | --- |
| `GET` | `/api/settings/pdf-design` | `200` | JSON | Get PDF page & header/footer design |
| `PUT` | `/api/settings/pdf-design` | `200` | JSON (`UpdateCompanyPdfSettingsRequest`) | Save PDF design |
| `POST` | `/api/settings/pdf-design/reset` | `200` | JSON | Reset PDF design to default template |
| `POST` | `/api/settings/pdf-design/preview` | `200` | Optional draft JSON → inline `application/pdf` | Render `pdf-design-preview.pdf` |
| `GET` | `/api/settings/pdf-design/assets` | `200` | JSON | List uploaded PDF image assets |
| `POST` | `/api/settings/pdf-design/assets` | `201` | `multipart/form-data` (`file`) | Upload a PDF design image asset |
| `GET` | `/api/settings/pdf-design/assets/{assetId}` | `200` | Binary image (`max-age=300, private`) | Download a PDF image asset |
| `DELETE` | `/api/settings/pdf-design/assets/{assetId}` | `204` | — | Delete a PDF image asset |

---

### 3.4 Customers (`ROLE_COMPANY_ACCOUNT`)

#### [`CustomerController.java`](../../backend/src/main/java/br/com/financial/customer/controller/CustomerController.java) (`/api/customers`)

| Method | Path | Status | Query / Content Type | Description |
| --- | --- | --- | --- | --- |
| `POST` | `/api/customers` | `201` | JSON (`CreateCustomerRequest`) | Create customer |
| `GET` | `/api/customers` | `200` | `search`, `includeInactive=false` | List/search customers |
| `GET` | `/api/customers/{id}` | `200` | — | Get customer by UUID |
| `GET` | `/api/customers/{id}/financial-history` | `200` | — | Get customer financial history |
| `PUT` | `/api/customers/{id}` | `200` | JSON (`UpdateCustomerRequest`) | Update customer |
| `POST` | `/api/customers/{id}/photo` | `200` | `multipart/form-data` (`file`) | Upload customer profile photo |
| `GET` | `/api/customers/{id}/photo` | `200` | Binary image (`max-age=300, private`) | Download customer profile photo |
| `DELETE` | `/api/customers/{id}/photo` | `200` | JSON | Remove customer profile photo |
| `POST` | `/api/customers/{id}/deactivate` | `200` | — | Soft-deactivate customer |
| `DELETE` | `/api/customers/{id}` | `204` | — | Delete customer (soft-delete semantics) |

---

### 3.5 Products & Inventory (`ROLE_COMPANY_ACCOUNT`)

#### [`ProductController.java`](../../backend/src/main/java/br/com/financial/product/controller/ProductController.java) (`/api/products`)

| Method | Path | Status | Query / Body | Description |
| --- | --- | --- | --- | --- |
| `POST` | `/api/products` | `201` | `CreateProductRequest` | Create product |
| `GET` | `/api/products` | `200` | `search`, `includeInactive=false` | List/search products |
| `GET` | `/api/products/{id}` | `200` | — | Get product by UUID |
| `PUT` | `/api/products/{id}` | `200` | `UpdateProductRequest` | Update product |
| `POST` | `/api/products/{id}/deactivate` | `200` | — | Soft-deactivate product |
| `DELETE` | `/api/products/{id}` | `204` | — | Delete product |

#### [`InventoryController.java`](../../backend/src/main/java/br/com/financial/inventory/controller/InventoryController.java) (`/api/inventory`)

| Method | Path | Status | Query / Body | Description |
| --- | --- | --- | --- | --- |
| `GET` | `/api/inventory/movements` | `200` | `productId`, `movementType` | List stock movement history |
| `POST` | `/api/inventory/movements` | `201` | `CreateStockMovementRequest` | Record manual stock movement |
| `POST` | `/api/inventory/validate` | `200` | `StockValidationRequest` | Validate stock availability for items |

---

### 3.6 Unified Reservations & Salles (`ROLE_COMPANY_ACCOUNT`)

#### [`ReservationController.java`](../../backend/src/main/java/br/com/financial/reservation/controller/ReservationController.java) (`/api/reservations`)

**Allowed lifecycle transitions:** `PENDING` → `CONFIRMED` \| `SALLE` \| `CANCELLED`; `CONFIRMED` → `SALLE` \| `CANCELLED`; `SALLE` → `CANCELLED`; `CANCELLED` is terminal. Creation supports optional `clientRequestId` for idempotency.

| Method | Path | Status | Query / Body / Notes | Description |
| --- | --- | --- | --- | --- |
| `POST` | `/api/reservations` | `201` | `CreateReservationRequest` | Create reservation |
| `POST` | `/api/reservations/salles` | `201` | `CreateReservationRequest` | Create directly in `SALLE` stage |
| `GET` | `/api/reservations` | `200` | `customerId`, `status`, `view` | List reservations / Salles |
| `GET` | `/api/reservations/summary` | `200` | — | Aggregated reservation summary |
| `GET` | `/api/reservations/payments` | `200` | `reservationId`, `status`, `paymentMethod` | List reservation payments |
| `GET` | `/api/reservations/{id}` | `200` | — | Get reservation detail |
| `PUT` | `/api/reservations/{id}` | `200` | `UpdateReservationRequest` | Update reservation |
| `PATCH` | `/api/reservations/{id}/name` | `200` | `UpdateReservationNameRequest` | Update custom display name |
| `PATCH` | `/api/reservations/{id}/status` | `200` | `UpdateReservationStatusRequest` | Transition lifecycle status |
| `POST` | `/api/reservations/{id}/status` | `200` | `UpdateReservationStatusRequest` | Transition lifecycle status (`POST` alias) |
| `POST` | `/api/reservations/{id}/cancel` | `200` | — | Cancel reservation & restore stock if allocated |
| `POST` | `/api/reservations/{id}/installments` | `201` | `AddReservationInstallmentRequest` | Add an installment |
| `PUT` | `/api/reservations/{id}/installments/schedule` | `200` | `UpdateReservationInstallmentScheduleRequest` | Reconfigure installment schedule |
| `POST` | `/api/reservations/{id}/payments` | `201` | `CreateReservationPaymentRequest` | Register payment (supports allocation & down payment) |
| `PUT` | `/api/reservations/{id}/payments/{paymentId}` | `200` | `UpdateReservationPaymentRequest` | Update payment |
| `POST` | `/api/reservations/{id}/payments/{paymentId}/cancel` | `200` | Optional `PaymentActionRequest` | Cancel payment |
| `POST` | `/api/reservations/{id}/payments/{paymentId}/refund` | `200` | Optional `PaymentActionRequest` | Refund payment |
| `DELETE` | `/api/reservations/{id}` | `204` | — | Delete cancelled reservation |
| `DELETE` | `/api/reservations/{id}/payments/{paymentId}` | `204` | — | Delete cancelled/eligible payment |
| `GET` | `/api/reservations/{id}/pdf` | `200` | `application/pdf` attachment (`no-store`) | Download branded PDF receipt/contract |

---

### 3.7 Installments & Payments (`ROLE_COMPANY_ACCOUNT`)

#### [`InstallmentController.java`](../../backend/src/main/java/br/com/financial/installment/controller/InstallmentController.java) (`/api/installments`)

| Method | Path | Status | Query / Body | Description |
| --- | --- | --- | --- | --- |
| `GET` | `/api/installments` | `200` | `saleId`, `status`, `overdueOnly` | List installments |
| `GET` | `/api/installments/upcoming` | `200` | `customerId`, `status`, `search`, `sortDir=asc`, `page=0`, `size=10` | Paginated upcoming payments view |
| `GET` | `/api/installments/{id}` | `200` | — | Get installment by UUID |
| `PUT` | `/api/installments/{id}/due-date` | `200` | `UpdateInstallmentDueDateRequest` | Update installment due date |

#### [`PaymentController.java`](../../backend/src/main/java/br/com/financial/payment/controller/PaymentController.java) (`/api`)

| Method | Path | Status | Query / Body | Description |
| --- | --- | --- | --- | --- |
| `POST` | `/api/installments/{installmentId}/payments` | `201` | `CreatePaymentRequest` | Register payment against an installment |
| `GET` | `/api/payments` | `200` | `installmentId`, `saleId`, `status`, `paymentMethod` | List payments |
| `GET` | `/api/payments/{id}` | `200` | — | Get payment by UUID |
| `PUT` | `/api/payments/{id}` | `200` | `UpdatePaymentRequest` | Update payment |
| `POST` | `/api/payments/{id}/cancel` | `200` | Optional `PaymentActionRequest` | Cancel payment |
| `POST` | `/api/payments/{id}/refund` | `200` | Optional `PaymentActionRequest` | Refund payment |
| `DELETE` | `/api/payments/{id}` | `204` | — | Delete cancelled/eligible payment |

---

### 3.8 Dashboard & Reports (`ROLE_COMPANY_ACCOUNT`)

#### [`DashboardController.java`](../../backend/src/main/java/br/com/financial/dashboard/controller/DashboardController.java) (`/api/dashboard`)

| Method | Path | Status | Query | Description |
| --- | --- | --- | --- | --- |
| `GET` | `/api/dashboard/financial-summary` | `200` | — | Overall financial KPIs |
| `GET` | `/api/dashboard/overdue-installments` | `200` | — | List overdue installments |
| `GET` | `/api/dashboard/monthly-report` | `200` | `year` (optional) | Monthly financial breakdown |
| `GET` | `/api/dashboard/inventory-report` | `200` | `lowStockThreshold=5` | Inventory health & low-stock report |

---

### 3.9 Desktop Mode Endpoints (`@Profile("desktop")` only)

When `APP_DESKTOP_API_TOKEN` is set, all endpoints below also require the `X-Desktop-Token` header.

#### [`DesktopLifecycleController.java`](../../backend/src/main/java/br/com/financial/desktop/DesktopLifecycleController.java) (`/api/desktop`)

| Method | Path | Status | Access | Description |
| --- | --- | --- | --- | --- |
| `GET` | `/api/desktop/status` | `200` | Public (`+ X-Desktop-Token`) | Returns `{ "edition": "DESKTOP", "status": "UP", "database": "SQLITE" }` |
| `POST` | `/api/desktop/shutdown` | `202` | Public (`+ X-Desktop-Token`) | Initiates graceful JVM shutdown (`403` if disabled or token unset) |

#### [`DesktopSetupController.java`](../../backend/src/main/java/br/com/financial/desktop/DesktopSetupController.java) (`/api/desktop/setup`)

| Method | Path | Status | Access | Description |
| --- | --- | --- | --- | --- |
| `GET` | `/api/desktop/setup/status` | `200` | Public (`+ X-Desktop-Token`) | Check whether first-run setup is completed |
| `POST` | `/api/desktop/setup/initialize` | `201` | Public (`+ X-Desktop-Token`) | Create initial company + account and return JWT (`409` if already initialized) |

#### [`DesktopBackupController.java`](../../backend/src/main/java/br/com/financial/desktop/DesktopBackupController.java) (`/api/desktop/backups` — `ROLE_COMPANY_ACCOUNT`)

| Method | Path | Status | Query / Body / Notes | Description |
| --- | --- | --- | --- | --- |
| `GET` | `/api/desktop/backups` | `200` | — | List backup archives |
| `POST` | `/api/desktop/backups` | `201` | Optional `{ destinationPath, encryptionPassword }` | Create ZIP backup archive |
| `GET` | `/api/desktop/backups/download` | `200` | `fileName` (`application/zip` attachment) | Download backup archive |
| `POST` | `/api/desktop/backups/inspect` | `200` | `InspectBackupRequest` | Validate archive manifest & compatibility |
| `POST` | `/api/desktop/backups/stage-restore` | `200` | `StageRestoreRequest` | Stage backup for restore on next restart |
| `GET` | `/api/desktop/backups/schedule` | `200` | — | Get automated backup schedule |
| `PUT` | `/api/desktop/backups/schedule` | `200` | `BackupScheduleConfig` | Update automated backup schedule |

---

## 4. Domain Enum Reference

| Enum | Values |
| --- | --- |
| `AccountType` | `SYSTEM_ADMIN`, `COMPANY_ACCOUNT` |
| `CompanyStatus` | `ACTIVE`, `INACTIVE` |
| `CustomerType` | `INDIVIDUAL`, `COMPANY` |
| `StockMovementType` | `SALE`, `PURCHASE`, `ADJUSTMENT`, `RETURN`, `CANCELLATION` |
| `ReservationStatus` | `PENDING`, `CONFIRMED`, `SALLE`, `CANCELLED` |
| `ReservationOrigin` | `RESERVATION`, `SALLE` |
| `InstallmentConfigurationMode` | `EQUAL`, `CUSTOM` |
| `InstallmentStatus` | `PENDING`, `PARTIALLY_PAID`, `PAID`, `OVERDUE` |
| `UpcomingPaymentStatus` | `UPCOMING`, `DUE_TODAY`, `OVERDUE`, `PARTIALLY_PAID`, `PAID` |
| `PaymentMethod` | `PIX`, `CASH`, `CREDIT_CARD`, `DEBIT_CARD`, `BANK_TRANSFER`, `OTHER` |
| `PaymentStatus` | `CONFIRMED`, `CANCELLED`, `REFUNDED` |
| `PaymentAllocationStrategy` | `PROGRESSIVE`, `REGRESSIVE` |
| `RemainingBalanceStrategy` | `KEEP_ON_INSTALLMENT`, `NEXT_INSTALLMENT`, `FINAL_INSTALLMENTS` |

---

## 5. Quick `curl` Examples

```bash
# 1. Unified login
curl -sS -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"owner@example.com","password":"YourPassword123!"}'

# 2. Call an authenticated company endpoint
curl -sS http://localhost:8080/api/dashboard/financial-summary \
  -H "Authorization: Bearer <accessToken>"

# 3. Refresh access token
curl -sS -X POST http://localhost:8080/api/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<refreshToken>"}'

# 4. Logout (revokes access and refresh tokens)
curl -sS -X POST http://localhost:8080/api/auth/logout \
  -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" \
  -d '{"refreshToken":"<refreshToken>"}'
```

---

## Related Documentation

- [Backend Architecture & Developer Guide (`docs/backend/README.md`)](../backend/README.md)
- [Database Architecture & Operations (`docs/database/README.md`)](../database/README.md)
- [Frontend Architecture & Developer Guide (`docs/frontend/README.md`)](../frontend/README.md)
- [Infrastructure, CI/CD & Release Automation (`docs/infrastructure/README.md`)](../infrastructure/README.md)
- [Project Overview (`README.md`)](../../README.md)
