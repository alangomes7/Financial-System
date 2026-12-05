# REST API

Base URL: `/api/v1` (with `/api/whatsapp` also mapped as an alias for the multi-tenant WhatsApp controller and webhook). Protected calls require `Authorization: Bearer <access-token>`. JSON validation and business errors are handled by `GlobalExceptionHandler` and returned as `ApiErrorResponse`. Pagination uses Spring pageable parameters (`page`, `size`, `sort`) with default size `20` and maximum size `100`.

## Public, authentication, and webhook endpoints

| Method | Endpoint | Auth | Notes |
|---|---|---|---|
| `GET` | `/api/v1/health` | Public | Database connectivity check (`200 UP` / `503 DOWN`) |
| `GET` | `/actuator/health/**`, `/actuator/info` | Public | Probes enabled; `health.show-details: never` |
| `GET` | `/v3/api-docs/**`, `/swagger-ui.html` | Public (non-prod) | Disabled in `production` profile |
| `POST` | `/api/v1/auth/company/login` | Public (rate-limited) | `COMPANY` login (`LoginRequest` → `TokenResponse`) |
| `POST` | `/api/v1/auth/admin/login` | Public (rate-limited) | `SYSTEM_ADMINISTRATOR` login |
| `POST` | `/api/v1/auth/refresh` | Public (rate-limited) | Rotates refresh token (`RefreshRequest` → `TokenResponse`) |
| `POST` | `/api/v1/auth/logout` | Public (rate-limited) | Revokes refresh token (`204 No Content`) |
| `GET` / `POST` | `/api/v1/webhooks/whatsapp` | Public (HMAC verified) | Legacy reminder webhook (`WHATSAPP_WEBHOOK_VERIFY_TOKEN` / `X-Hub-Signature-256`) |
| `GET` / `POST` | `/api/v1/whatsapp/webhook` (and `/api/whatsapp/webhook`) | Public (HMAC verified) | Multi-tenant Meta webhook (`APP_WHATSAPP_WEBHOOK_VERIFY_TOKEN` / raw-body `X-Hub-Signature-256`) |

## System administrator APIs (`ROLE_SYSTEM_ADMINISTRATOR`)

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/v1/admin/companies` | List companies (`search`, `active`, paginated) |
| `GET` | `/api/v1/admin/companies/{id}` | Get company details |
| `POST` | `/api/v1/admin/companies` | Create company + `COMPANY` auth account + default categories/cash accounts/reminder rules |
| `PUT` | `/api/v1/admin/companies/{id}` | Update company profile/settings |
| `POST` | `/api/v1/admin/companies/{id}/activate` | Activate company and account |
| `POST` | `/api/v1/admin/companies/{id}/deactivate` | Deactivate company and revoke sessions |
| `POST` | `/api/v1/admin/companies/{id}/reset-password` | Reset company account password (`204 No Content`) |

## Company operational APIs (`ROLE_COMPANY`)

All endpoints below resolve `companyId` strictly from the authenticated `COMPANY` JWT via `PrincipalResolver.requireCompany`.

| Module | Endpoints |
|---|---|
| **Company settings** | `GET /company`, `PUT /company` |
| **Customers** | `GET/POST /customers`, `GET/PUT/DELETE /customers/{id}` (`DELETE` soft-deactivates) |
| **Products** | `GET/POST /products`, `GET/PUT/DELETE /products/{id}` (`name`, `quantity`, `price`); `GET/POST /products/{id}/movements`; `POST /products/invoice-lines`, `GET /products/{id}/invoice-lines` |
| **Sales** | `GET/POST /sales`, `GET /sales/{id}`, `POST /sales/{id}/confirm`, `PUT /sales/{id}/installments` (adjust planned or unpaid installment balances), `POST /sales/{id}/cancel`, `POST /sales/{id}/payments`, `GET /sales/{id}/receivables`, `GET /sales/{id}/pdf` (non-fiscal `application/pdf` receipt) |
| **Receivables** | `GET /finance/receivables`, `GET /finance/receivables/{id}`, `POST /finance/receivables/{id}/payments`, `POST /finance/receivables/{id}/cancel`, `POST /finance/receivables/{id}/write-off` |
| **Expense categories** | `GET/POST /finance/expense-categories`, `PUT/DELETE /finance/expense-categories/{id}` |
| **Expenses** | `GET/POST /finance/expenses`, `GET /finance/expenses/{id}`, `POST /finance/expenses/{id}/cancel`, `GET/POST /finance/expenses/{id}/attachments`, `GET /finance/expenses/{id}/attachments/{attachmentId}/download`, `DELETE /finance/expenses/{id}/attachments/{attachmentId}` |
| **Payables** | `GET /finance/payables`, `GET /finance/payables/{id}`, `POST /finance/payables/{id}/payments`, `POST /finance/payables/{id}/cancel` |
| **Payments & cash** | `GET/POST /finance/payments` (optional `Idempotency-Key`), `GET /finance/payments/{id}`, `POST /finance/payments/{id}/reverse` (`Idempotency-Key`), `POST /finance/payments/{id}/refund` (`Idempotency-Key`); `GET/POST /finance/cash-accounts`, `PUT/DELETE /finance/cash-accounts/{id}`; `GET /finance/cash-flow`, `GET /finance/reconciliation` |
| **Notifications** | `GET /notifications`, `POST /notifications/generate`, `POST /notifications/send`, `POST /notifications/{id}/retry`, `GET /notifications/rules`, `PUT /notifications/rules/{id}`, `PUT /notifications/preferences/{customerId}` |
| **Reminders** | `GET /reminders/config`, `GET /reminders/compose`, `GET /reminders`, `GET /reminders/{id}`, `POST /reminders/whatsapp` (`multipart/form-data`), `POST /reminders/{id}/send`, `GET /reminders/{id}/attachments/{attachmentId}/download`, `DELETE /reminders/{id}/attachments/{attachmentId}` |
| **WhatsApp Cloud API** | Mounted at `/api/v1/whatsapp` and `/api/whatsapp` (mutating endpoints rate-limited): `GET/DELETE /integration`, `POST /integration/embedded-signup`, `POST /integration/test`, `POST /messages/{text,document,image}`, `GET /messages`, `GET /messages/{id}`, `GET /messages/{id}/status`, `GET /media/{mediaId}`, `GET/POST /templates`, `POST /templates/sync`, `DELETE /templates/{id}`, `GET/PUT /customers/{customerId}/policy`. See [WhatsApp Integration](whatsapp-integration.md) |
| **Fiscal (birds)** | `POST/GET /fiscal/birds`, `GET /fiscal/birds/{id}` (backend API only) |
| **Reports** | `GET /reports/export?type={RECEIVABLES\|PAYABLES\|INCOME_EXPENSE\|CASH_FLOW\|SALES\|CUSTOMERS_SUPPLIERS}&format={csv\|xlsx\|pdf}&from=...&to=...` |

> **Removed / inactive endpoints:** Legacy `/api/v1/auth/login`, `/api/v1/accounts`, `/api/v1/suppliers`, `/api/v1/finance/negotiations`, and payroll statement endpoints have been removed.
