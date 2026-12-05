# WhatsApp Cloud API Integration

## Overview

The system provides a production-oriented, multi-tenant WhatsApp Business integration powered by the official **Meta WhatsApp Cloud API** (defaulting to Graph API `v24.0`). Each company (`COMPANY` account) connects and operates its own WhatsApp Business Account (WABA) and phone number independently, with strict `company_id` isolation across database records, encrypted credentials, private media storage, rate limits, background outbox workers, and webhooks.

Customers do not authenticate into the application; companies manage their own customer records, opt-in/opt-out consent, and outbound communications.

---

## Architecture

The Spring Boot module is isolated under `br.com.financial.whatsapp` with nine subpackages:

- `config` (`WhatsAppProperties`, `WhatsAppAsyncConfig`) — typed configuration properties (`app.whatsapp.*`) and dedicated async executor (`whatsappTaskExecutor`).
- `security` (`WhatsAppTokenCipher`, `WhatsAppWebhookSignatureVerifier`, `WhatsAppRateLimitInterceptor`) — AES-256-GCM token encryption, constant-time HMAC-SHA256 `X-Hub-Signature-256` verification against raw request bytes, and per-company rate limiting.
- `entity` (`WhatsAppIntegrationEntity`, `WhatsAppMessageEntity`, `WhatsAppMediaEntity`, `WhatsAppMessageStatusEntity`, `WhatsAppWebhookEventEntity`, `WhatsAppTemplateEntity`, plus status/type/purpose enums).
- `repository` — company-scoped Spring Data JPA repositories, including PostgreSQL `FOR UPDATE SKIP LOCKED` outbox claiming.
- `dto` — request and response records; access tokens and Meta secrets are never returned in API responses.
- `client` (`WhatsAppCloudClient`, `WhatsAppCloudException`) — Meta Graph API HTTP client with connect/read timeouts, OAuth code exchange, phone profile lookup, WABA app subscription, multipart media upload, text/document/image/template sends, template sync, and transient vs. ambiguous-timeout classification.
- `service` (`WhatsAppIntegrationService`, `WhatsAppMessageService`, `WhatsAppOutboxProcessor`, `WhatsAppMediaValidator`, `WhatsAppMediaService`, `WhatsAppPolicyService`, `WhatsAppTemplateService`, `WhatsAppSalePort`) — business orchestration, transactional outbox, retries, media validation, 24-hour customer service window and template enforcement, and decoupled sales port.
- `webhook` (`WhatsAppWebhookController`, `WhatsAppWebhookProcessor`) — `GET` hub challenge verification, `POST` raw-body signature verification, event persistence before acknowledgement, SHA-256 deduplication, and asynchronous status/inbound processing.
- `controller` (`WhatsAppController`) — REST endpoints mounted under `/api/v1/whatsapp` (and `/api/whatsapp` alias), deriving `companyId` strictly from the authenticated JWT (`PrincipalResolver.requireCompany`).

### Decoupling from Sales and Payments

The `whatsapp` module has no direct dependency on `SaleService`, `SaleModel`, or payment/receivable services. It defines `WhatsAppSalePort` (`existsSaleOwnedByCompanyAndCustomer`, `generateLatestSalePdf`), implemented in `br.com.financial.sale.SaleWhatsAppPortAdapter` using `SaleRepository` and `SaleDocumentPdfService` (`GET /api/v1/sales/{id}/pdf`).

The legacy `/api/v1/reminders` and `/api/v1/webhooks/whatsapp` endpoints remain intact for backward compatibility with the scheduled receivable reminder workflow.

---

## Database Schema (Flyway V29 + V30)

Migrations `V29__Create_whatsapp_integration_module.sql` and `V30__Enhance_whatsapp_integration_module.sql` manage:

1. `whatsapp_integrations` — per-company connection (`company_id` unique), `business_account_id`, `phone_number_id` (partial unique index where `status = 'CONNECTED'`), `display_phone_number`, `verified_name`, `access_token_ciphertext` (AES-256-GCM), `token_expires_at`, `status` (`CONNECTED`, `DISCONNECTED`, `ERROR`), `last_error`, `connected_at`, `updated_at`, `disconnected_at`, `connected_by`.
2. `whatsapp_messages` — transactional outbox (`QUEUED`, `RETRYING`, `SENT`, `DELIVERED`, `READ`, `FAILED`), `company_id`, composite foreign keys `(company_id, integration_id)`, `(company_id, customer_id)`, `(company_id, sale_id)`, `message_type` (`TEXT`, `DOCUMENT`, `IMAGE`, `TEMPLATE`), `purpose` (`GENERAL`, `SALES_STATEMENT`, `PAYMENT_REMINDER`, `PAYMENT_CONFIRMATION`, `TEST`), `template_name`, `template_language`, `template_parameters` (`jsonb`), `idempotency_key` unique per `(company_id, idempotency_key)`, `provider_message_id`, `retry_count`, `next_attempt_at`, `locked_until`, `provider_request_started_at`, `ambiguous_outcome`, and lifecycle timestamps.
3. `whatsapp_media` — attachment metadata (`original_filename`, `content_type` in `application/pdf`, `image/jpeg`, `image/png`, `file_size`, `storage_key`, `provider_media_id`, `sha256_checksum`, `uploaded_to_provider_at`). Binaries are stored in private per-company filesystem storage (`AttachmentStorage`), never in PostgreSQL.
4. `whatsapp_message_statuses` — immutable delivery timeline (`QUEUED`, `RETRYING`, `SENT`, `DELIVERED`, `READ`, `FAILED`), `occurred_at`, `provider_timestamp`, `webhook_event_id`, `detail`.
5. `whatsapp_webhook_events` — raw JSONB webhook archive with unique SHA-256 `event_key`, `phone_number_id`, `event_type`, `received_at`, `processed_at`, `processing_error`, `retry_count`, `next_retry_at`.
6. `whatsapp_templates` — per-company Meta templates (`template_name`, `language_code` unique per company), `provider_template_id`, `status` (`PENDING`, `APPROVED`, `REJECTED`, `PAUSED`), `category`, `body_preview`, `parameter_count`, `last_synced_at`.

Customer opt-in/opt-out and 24-hour customer service window timestamps (`whatsapp_enabled`, `opted_out`, `whatsapp_consent_at`, `whatsapp_opt_out_at`, `last_inbound_whatsapp_at`) live on `notification_preferences` (scoped by `company_id` and `customer_id`).

---

## Environment Variables

Keep all secrets on the backend only. Never expose them via `NEXT_PUBLIC_*`.

| Variable | Required | Default | Purpose |
| --- | --- | --- | --- |
| `APP_WHATSAPP_GRAPH_API_URL` | No | `https://graph.facebook.com/v24.0` | Meta Graph API base URL |
| `APP_WHATSAPP_META_APP_ID` | Yes | — | Meta App ID (also sent safely by backend integration metadata for Embedded Signup SDK init) |
| `APP_WHATSAPP_META_APP_SECRET` | Yes | — | Meta App Secret for OAuth code exchange and `X-Hub-Signature-256` verification |
| `APP_WHATSAPP_EMBEDDED_SIGNUP_CONFIG_ID` | For browser SDK | — | Meta Embedded Signup Configuration ID (`FB.login` `config_id`) |
| `APP_WHATSAPP_REDIRECT_URI` | Optional | — | Exact OAuth redirect URI if required by your Meta App OAuth flow |
| `APP_WHATSAPP_TOKEN_ENCRYPTION_KEY` | Yes | — | Base64-encoded 32 random bytes for AES-256-GCM token encryption |
| `APP_WHATSAPP_WEBHOOK_VERIFY_TOKEN` | Yes | — | Random shared token verified during Meta `GET` webhook handshake |
| `APP_WHATSAPP_DEFAULT_COUNTRY_CODE` | No | `55` | Default E.164 country prefix when normalizing customer numbers |
| `APP_WHATSAPP_OUTBOX_ENABLED` | No | `true` | Enables background outbox polling and async dispatch |
| `APP_WHATSAPP_OUTBOX_POLL_INTERVAL_MS` | No | `5000` | Outbox poll interval in ms |
| `APP_WHATSAPP_OUTBOX_BATCH_SIZE` | No | `20` | Max messages claimed per poll |
| `APP_WHATSAPP_WEBHOOK_RETRY_INTERVAL_MS` | No | `30000` | Sweep interval for pending/retried webhook events |
| `APP_WHATSAPP_MAX_RETRIES` | No | `4` | Max retry attempts for transient Meta errors (`429`, `5xx`, connect errors) |
| `APP_WHATSAPP_RETRY_BASE_DELAY_SECONDS` | No | `30` | Exponential backoff base delay in seconds |
| `APP_WHATSAPP_MAX_IMAGE_SIZE_BYTES` | No | `5242880` | Max image size (5 MB) |
| `APP_WHATSAPP_MAX_DOCUMENT_SIZE_BYTES` | No | `16777216` | Max PDF size (16 MB) |
| `APP_WHATSAPP_RATE_LIMIT_REQUESTS_PER_MINUTE` | No | `60` | Per-company mutating WhatsApp API limit per minute |
| `APP_WHATSAPP_CONNECT_TIMEOUT_MS` | No | `5000` | Meta HTTP connect timeout |
| `APP_WHATSAPP_READ_TIMEOUT_MS` | No | `15000` | Meta HTTP read timeout |

Generate `APP_WHATSAPP_TOKEN_ENCRYPTION_KEY` (32 random bytes, Base64):

```powershell
$bytes = [byte[]]::new(32)
[Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
[Convert]::ToBase64String($bytes)
```

Store the encryption key in a managed secret vault and back it up safely. Losing it renders stored tokens unreadable; rotate keys via an offline re-encryption migration.

---

## Meta Application & Embedded Signup Setup

1. Create a Meta Developer App (Business type) and add the **WhatsApp** and **Facebook Login for Business** products.
2. Complete Meta **Business Verification** and submit **App Review** for:
   - `whatsapp_business_management`
   - `whatsapp_business_messaging`
   - `business_management`
3. Create an **Embedded Signup Configuration** under Facebook Login for Business, selecting the WhatsApp Embedded Signup flow and obtaining the `config_id` (`APP_WHATSAPP_EMBEDDED_SIGNUP_CONFIG_ID`).
4. Add your frontend HTTPS origin(s) to **Valid OAuth Redirect URIs** / **Allowed Domains for JavaScript SDK** in the Meta App Dashboard.
5. In the web UI (`/dashboard/settings/integrations/whatsapp`), `WhatsAppConnectButton` loads `https://connect.facebook.net/en_US/sdk.js`, listens for the `WA_EMBEDDED_SIGNUP` `postMessage` (`waba_id`, `phone_number_id`), launches `FB.login` with `response_type: "code"`, and submits `{ code, businessAccountId, phoneNumberId }` to `POST /api/v1/whatsapp/integration/embedded-signup`.
6. The backend exchanges the authorization code server-side with `client_secret`, fetches phone metadata (`display_phone_number`, `verified_name`), calls `POST /{waba_id}/subscribed_apps`, and stores only the AES-256-GCM ciphertext.

> **Note:** Production Embedded Signup requires real Meta app credentials and Meta approval. When server credentials are not configured, the API reports `serverConfigured: false` and blocks onboarding honestly instead of simulating a connection.

---

## Webhook Configuration

1. Configure Meta Webhooks callback URL:
   - `https://<your-api-host>/api/v1/whatsapp/webhook` (or `/api/whatsapp/webhook`)
2. Set the Verify Token to `APP_WHATSAPP_WEBHOOK_VERIFY_TOKEN`.
3. Subscribe to the **`messages`** field on the WhatsApp Business Account object.
4. Verification & security behavior:
   - `GET` validates `hub.mode=subscribe` and `hub.verify_token` using `MessageDigest.isEqual`.
   - `POST` validates `X-Hub-Signature-256` using HMAC-SHA256 with `APP_WHATSAPP_META_APP_SECRET` over the exact raw `byte[]` request body.
   - Events are persisted to `whatsapp_webhook_events` (deduplicated via SHA-256 `event_key`) **before** returning `200 OK`, and processed asynchronously by `WhatsAppWebhookProcessor`.
   - Status updates (`sent`, `delivered`, `read`, `failed`) correlate strictly to the active company owning `phone_number_id` and update both `whatsapp_messages` and `whatsapp_message_statuses`.
   - Inbound customer messages update `last_inbound_whatsapp_at` (opening/refreshing the 24-hour customer service window) and automatically honor opt-out keywords (`PARAR`, `SAIR`, `CANCELAR`, `STOP`, `UNSUBSCRIBE`, `OPTOUT`).

---

## REST API Endpoints

All authenticated endpoints require `Authorization: Bearer <COMPANY JWT>` and derive `companyId` from the token. Mounted at both `/api/v1/whatsapp` and `/api/whatsapp`:

- `GET /integration` — current connection state and safe SDK metadata (never returns tokens)
- `POST /integration/embedded-signup` — complete Meta Embedded Signup onboarding
- `DELETE /integration` — disconnect and revoke stored token
- `POST /integration/test` — queue a policy-checked test message
- `POST /messages/text` — queue free-form text (inside 24h window) or approved Meta template message
- `POST /messages/document` — multipart upload of `application/pdf` (up to 16 MB) or `useLatestSalePdf=true` for a company-owned sale
- `POST /messages/image` — multipart upload of `image/jpeg` or `image/png` (up to 5 MB)
- `GET /messages` — paginated history filterable by `customerId`, `saleId`, `status`, `purpose`
- `GET /messages/{id}` — message details
- `GET /messages/{id}/status` — current status plus chronological `whatsapp_message_statuses` history
- `GET /media/{mediaId}` — company-scoped attachment download with `X-Content-Type-Options: nosniff`
- `GET /templates`, `POST /templates`, `POST /templates/sync`, `DELETE /templates/{id}` — template management & Meta sync
- `GET /customers/{customerId}/policy`, `PUT /customers/{customerId}/policy` — customer opt-in/opt-out & 24h window inspection

Additionally, `GET /api/v1/sales/{id}/pdf` generates and downloads the latest sale statement PDF.

---

## Messaging Policies, Outbox & Duplicate Prevention

- **Opt-in / Opt-out**: Messages require `whatsapp_enabled = true`, `opted_out = false`, and `whatsapp_consent_at != null`.
- **24-hour Customer Service Window**: Free-form text, PDFs, and images require `last_inbound_whatsapp_at` within the past 24 hours. Outside that window, callers must select an `APPROVED` Meta template registered in `whatsapp_templates`.
- **Transactional Outbox**: `WhatsAppMessageService` saves the `QUEUED` record in the DB transaction and schedules async dispatch via `TransactionSynchronization.afterCommit`, backed by a `5s` PostgreSQL `FOR UPDATE SKIP LOCKED` poller.
- **Idempotency & Ambiguous Timeouts**: Every send requires a per-company `idempotencyKey`. External HTTP calls execute outside DB transactions. Transient HTTP `429`/`5xx` and connect errors trigger exponential backoff (`RETRYING`, up to `max-retries`). Read timeouts (`SocketTimeoutException` / `EOFException`) on `POST /messages` mark the message `FAILED` with `ambiguousOutcome = true` and **do not auto-retry** so customers do not receive duplicate messages.

---

## Local Development

1. Start PostgreSQL (`docker compose up -d --wait postgres`).
2. Set `APP_WHATSAPP_TOKEN_ENCRYPTION_KEY`, `APP_WHATSAPP_META_APP_ID`, `APP_WHATSAPP_META_APP_SECRET`, and `APP_WHATSAPP_WEBHOOK_VERIFY_TOKEN` in `.env`.
3. Expose the backend port over HTTPS using a tunnel (e.g., `ngrok` or Cloudflare Tunnel) and register `https://<tunnel-host>/api/v1/whatsapp/webhook` in the Meta App Dashboard.
4. Use a Meta **test WABA and test phone number** during development. Never disable `X-Hub-Signature-256` verification.

## Production Deployment

- Run with `SPRING_PROFILES_ACTIVE=production` behind TLS-terminating ingress (`app.security.require-https=true`).
- Provide all secrets via a secret manager (`APP_WHATSAPP_TOKEN_ENCRYPTION_KEY`, `APP_WHATSAPP_META_APP_SECRET`, `APP_WHATSAPP_WEBHOOK_VERIFY_TOKEN`).
- Persist `APP_ATTACHMENTS_STORAGE_DIR` on encrypted, backed-up block/file storage.
- Monitor `whatsapp_messages` with `status = 'FAILED'` or `ambiguous_outcome = true` and `whatsapp_webhook_events` where `processing_error IS NOT NULL`.

## Testing

- **Backend**:
  - Compile main sources: `cd backend; .\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" compile`
  - Run WhatsApp & Sale PDF tests: `.\mvnw.cmd -o "-Daether.syncContext.named.factory=rwlock-local" surefire:test "-Dtest=br.com.financial.whatsapp.**.*Test,br.com.financial.sale.SaleDocumentPdfServiceTest"`
- **Frontend**:
  - `cd frontend; npm run lint && npm run typecheck && npm test && npm run build`
