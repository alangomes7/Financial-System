# Security

## Implemented controls

- **Stateless HS256 JWT + session revocation check:** `AuthTokenConfiguration` verifies JWT signatures (`APP_AUTH_JWT_SECRET`, >= 32 bytes Base64), `iss`, TTLs (`PT15M` access / `P30D` refresh defaults), and checks `refresh_tokens` (`sid`), account `is_active`, and company `is_active` on every request.
- **Argon2id password hashing:** `PasswordEncoderConfiguration` (`Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8()`), with timing-equalized authentication checks and SHA-256 refresh token hashing + `FOR UPDATE` rotation.
- **Role and tenant isolation:** `SecurityConfig` enforces URL role rules (`SYSTEM_ADMINISTRATOR` vs `COMPANY`, `anyRequest().denyAll()`), `@EnableMethodSecurity`, and `PrincipalResolver` resolving `companyId` exclusively from the authenticated JWT.
- **Rate limiting:** `AuthRateLimitInterceptor` limits `POST /api/v1/auth/**` per `remoteAddr:URI` (default `10 req/min`); `WhatsAppRateLimitInterceptor` limits mutating `/api/v1/whatsapp/**` routes per `company:<companyId>` bucket (default `60 req/min`).
- **Validation & safe downloads:** Bean Validation, `@ValidCpf`, multipart size limits (`16MB` file / `25MB` request), `WhatsAppMediaValidator` (MIME, extension, magic-byte, and size checks), `X-Content-Type-Options: nosniff` on PDF/attachment/media downloads, and `GlobalExceptionHandler` suppressing stack traces.
- **WhatsApp Cloud API security:** Per-company OAuth access tokens encrypted at rest using AES-256-GCM (`WhatsAppTokenCipher`, `APP_WHATSAPP_TOKEN_ENCRYPTION_KEY`) and never returned in responses; raw-body HMAC-SHA256 `X-Hub-Signature-256` verification on both `/api/v1/whatsapp/webhook` and `/api/v1/webhooks/whatsapp`.
- **Production guardrails:** `application-production.yml` requires HTTPS (`app.security.require-https=true`), explicit HTTPS CORS origins, HSTS (`includeSubDomains`, `maxAge=31536000`), and disables Swagger/OpenAPI; `SystemAdminBootstrapService.verifyProductionSafety()` refuses startup in `production` if an active `dev@financial.com` seed account exists.
- **Audit & DB integrity:** `audit_events` (`AuditService`), composite `(company_id, id)` tenant foreign keys, and company-scoped unique indexes (`V24`, `V28`–`V30`).

## Risks and recommended improvements

- **Development seed:** `V26__Seed_development_system_admin.sql` seeds `dev@financial.com` for local development only; never run or leave it active in production (enforced on startup in `production` profile).
- **Secret management & rotation:** Store `DB_PASSWORD`, `APP_AUTH_JWT_SECRET`, `APP_WHATSAPP_TOKEN_ENCRYPTION_KEY`, `APP_WHATSAPP_META_APP_SECRET`, webhook verify tokens, and mail credentials in a managed secret store; rotating `APP_WHATSAPP_TOKEN_ENCRYPTION_KEY` requires re-encrypting stored tokens.
- **Additional hardening:** Add refresh-token-family reuse detection, restrict Swagger/OpenAPI in shared non-production environments, add malware scanning for uploaded attachments/media, add structured request correlation IDs and security alerting, evaluate PostgreSQL RLS for defense in depth, and formalize LGPD retention/deletion policies.

See [Production Security Checklist](production-security.md), [Multi-Tenancy](MULTI_TENANCY.md), and [WhatsApp Integration](whatsapp-integration.md).
