# User Roles and Permissions

The database constraint in `V22__Create_auth_accounts_and_multi_company_schema.sql` (`auth_accounts`) permits exactly two account types: `SYSTEM_ADMINISTRATOR` and `COMPANY`. There is no customer login role and no sub-role or staff user model inside a company.

| Account type | Implemented permissions |
|---|---|
| `SYSTEM_ADMINISTRATOR` | Sign in at `/admin/login` (`POST /api/v1/auth/admin/login`); list, view, create, update, activate, deactivate, and reset company account passwords through `/api/v1/admin/companies` (`/admin/companies` UI). Denied access to company operational endpoints (`403 Forbidden`). |
| `COMPANY` | Sign in at `/login` (`POST /api/v1/auth/company/login`); access own company settings (`/api/v1/company`, `/settings`) and manage company-owned modules: customers, simplified products, sales (including installment adjustment and PDF receipt), receivables, reminders, expenses, payables, payments and cash accounts, WhatsApp Cloud API integration, reports, and backend `/api/v1/fiscal/birds` records. |
| Customer record | No authentication or platform access; managed internally by its owning `COMPANY` account. |

Authorization is enforced in `SecurityConfig` (`ROLE_SYSTEM_ADMINISTRATOR` and `ROLE_COMPANY` URL rules with `anyRequest().denyAll()`), `@PreAuthorize` method security, and `PrincipalResolver.requireCompany` / `PrincipalResolver.requireSystemAdmin`. Company services receive `companyId` from the authenticated JWT principal rather than accepting a tenant ID from the client. On the frontend, `ProtectedRoute` and `frontend/src/lib/permissions.ts` (`isSystemAdministrator`, `isCompanyAccount`, `canManageMasterData`) enforce matching workspace routing.

## Authentication flow

Login returns a short-lived HS256 JWT access token (`PT15M` default) and an opaque refresh token (`P30D` default, stored as a SHA-256 hash in `refresh_tokens`). `AuthTokenConfiguration.jwtDecoder` validates every access token's `sid` claim against active, non-revoked sessions and active account/company flags. `POST /api/v1/auth/refresh` rotates refresh tokens atomically, and `POST /api/v1/auth/logout` revokes the session.

## Lifecycle status

Administrator creation, updates, activation/deactivation, and password resets are implemented. Commercial SaaS subscription activation, automated expiration, payment-failure suspension, and self-service reactivation are planned.

See [Multi-Tenancy](MULTI_TENANCY.md), [Security](SECURITY.md), and [API Reference](api.md).
