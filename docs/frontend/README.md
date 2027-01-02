# Frontend Architecture & Developer Guide

The **Financial System** frontend (`financial-system-frontend` v`0.1.1`) is a **Next.js App Router** application built with **React 19**, **TypeScript**, and **Tailwind CSS v4**. It builds for both standard web hosting and static export inside the Tauri desktop shell.

| Capability | Technology / Configuration |
| --- | --- |
| Framework & UI | Next.js `16.5.3` (App Router), React `19.0.0`, Lucide React `0.475.0` |
| Language & Styling | TypeScript `5.8.2` (`strict: true`, alias `@/*` → `./src/*`), Tailwind CSS `4.0.0` (`@tailwindcss/postcss`) |
| Runtime | Node.js `24` ([`frontend/.nvmrc`](../../frontend/.nvmrc)) |
| Linting & Testing | ESLint `9` (`eslint-config-next`, `eslint-plugin-react-hooks`), Node built-in test runner (`node --test`) |
| Build Targets | Standard web build (`.next`) & static desktop export (`NEXT_DESKTOP_EXPORT=true` → `frontend/out/`, `trailingSlash: true`, `images.unoptimized: true`) |

---

## 1. Application Shell & Provider Hierarchy

Root layout [`frontend/src/app/layout.tsx`](../../frontend/src/app/layout.tsx) composes the global providers around every page:

```mermaid
flowchart TD
    Root["RootLayout (app/layout.tsx)"] --> Locale["LocaleProvider (en / pt-BR)"]
    Locale --> Toast["ToastProvider"]
    Toast --> Gate["DesktopRuntimeGate\n(Tauri sidecar readiness & offline banner)"]
    Gate --> Auth["AuthProvider\n(JWT session, company profile & branding)"]
    Auth --> Shell["AppShell\n(TopBar, TopCascadeMenu, SidebarDrawer)"]
    Shell --> Pages["App Router Pages (18 routes)"]
```

### Source Directory Layout (`frontend/src/`)

| Directory | Contents |
| --- | --- |
| `app/` | 18 App Router page routes (`page.tsx`), root `layout.tsx`, and `globals.css` |
| `components/` | Reusable UI and feature modules: `auth/`, `company/`, `desktop/`, `installments/`, `layout/`, `payments/`, `pdf/`, `pdf-editor/`, `quick-add/`, `ui/`, `whatsapp/` |
| `lib/` | HTTP client, typed API namespaces, React contexts, Tauri IPC bridge, i18n dictionaries, currency/schedule/allocation helpers, file validation/saving, and WhatsApp URL helpers |
| `types/` | Shared API DTO and domain TypeScript contracts (`types/api.ts`) |

---

## 2. Routes & Navigation

> **Static-export routing convention:** Detail pages use query parameters (`/customers/detail?id=...`, `/reservations/detail?id=...`) rather than dynamic `[id]` segments so the app cleanly exports as static HTML (`output: "export"`) for Tauri desktop packaging.

Navigation menus are defined per role in [`frontend/src/lib/navigation.ts`](../../frontend/src/lib/navigation.ts) (`COMPANY_NAV_ITEMS` and `ADMIN_NAV_ITEMS`).

### Entry, Auth & Setup

| Route | Purpose |
| --- | --- |
| `/` | Root entry redirect based on session/role |
| `/login` | Unified login screen for Company Account & System Administrator |
| `/setup` | Desktop first-run setup wizard |

### Company Account Routes

| Route | Purpose |
| --- | --- |
| `/dashboard` | Financial summary KPIs, upcoming payments, monthly report, overdue watch, and inventory health |
| `/customers` | Customer directory, search, and creation |
| `/customers/detail` | Customer profile, CPF/CNPJ details, photo upload, and financial history (`?id=...`) |
| `/reservations` | Unified reservations and finalized sales ("Salles") list, filters, and creation |
| `/reservations/detail` | Reservation/Salle lifecycle transitions, items, installment schedule, payments, and PDF export (`?id=...`) |
| `/products` | Product catalog CRUD and live stock counts |
| `/inventory` | Stock movement ledger, manual adjustments, and low-stock report |
| `/installments` | Installment listing, status/overdue filters, and due-date updates |
| `/payments` | Payment history, method filters, registration, cancellation, and refund |
| `/company-profile` | Company details, tax identification, and branding |
| `/settings` | Login credentials, company branding, interactive PDF header/footer editor, and desktop backup/autostart settings |

### Legacy Sales Redirect Routes

Maintained for backwards compatibility after unifying sales ("Salles") into reservations:

| Route | Redirect Target |
| --- | --- |
| `/sales` | `/reservations?view=salles` |
| `/sales/new` | `/reservations?new=1&mode=salle` *(preserves optional `customerId`)* |
| `/sales/detail` | `/reservations/detail?id=...` *(or `/reservations?view=salles` when no `id`)* |

### System Administrator Route

| Route | Purpose |
| --- | --- |
| `/admin/companies` | Register, update, activate/deactivate tenant companies, and reset company credentials |

---

## 3. API Layer, Authentication & Session Persistence

### 3.1 HTTP Client ([`api-client.ts`](../../frontend/src/lib/api-client.ts))

- **`apiRequest<T>`:** Sends JSON requests with automatic `Authorization: Bearer <token>` and `X-Desktop-Token` headers, query-string encoding, structured `ApiError` responses (including `getFieldErrorMap()` for form validation), and a backend-unavailability callback when `fetch` fails (`status === 0`). On `401`, performs a **single-flight token refresh** (`refreshPromise` → `/api/admin/auth/refresh` or `/api/auth/refresh`) and retries once before invoking the unauthorized listener (`/login?expired=1`).
- **`apiUpload<T>`:** Uses `XMLHttpRequest` for multipart uploads with live progress reporting (`onProgress`), desktop token headers, and automatic `401` refresh-and-retry.
- **`apiFetchBlob` & `triggerBrowserDownload`:** Authenticated binary downloads (PDFs, logos, customer photos, backups), parsing both RFC 5987 `filename*` (UTF-8) and standard `filename` from `Content-Disposition`.

### 3.2 Typed API Namespaces ([`api.ts`](../../frontend/src/lib/api.ts))

All backend endpoints are wrapped in **15 exported namespaces**:

`authApi`, `companyApi`, `adminCompaniesApi`, `dashboardApi`, `customersApi`, `productsApi`, `inventoryApi`, `salesApi`, `installmentsApi`, `paymentsApi`, `settingsApi`, `desktopSetupApi`, `desktopBackupApi`, `reservationsApi`, `pdfDesignApi`.

### 3.3 Session Persistence ([`session-storage.ts`](../../frontend/src/lib/session-storage.ts))

- **Web mode:** Stores `StoredSession` JSON in `localStorage` under `financial_auth_session`.
- **Desktop (Tauri) mode:** Keeps the session in memory and persists it via Tauri secure-vault IPC commands (`load_secure_auth_session`, `save_secure_auth_session`, `clear_secure_auth_session`). On first launch after upgrading from a legacy build, any existing `localStorage` session is migrated to the secure vault and removed from `localStorage`.

### 3.4 Auth Context ([`auth-context.tsx`](../../frontend/src/lib/auth-context.tsx))

- On startup, hydrates stored credentials and verifies them against `GET /api/auth/me`. If the backend is transiently unreachable (`ApiError` with `status === 0`), stored credentials are preserved.
- For `COMPANY_ACCOUNT` users, loads company profile, settings, and an authenticated blob object URL for the company logo (automatically revoking previous object URLs on update/unmount).
- Routes `SYSTEM_ADMIN` → `/admin/companies` and `COMPANY_ACCOUNT` → `/dashboard`.
- Subscribes to the Tauri `desktop://logout-requested` event to trigger clean logout from the native shell menu.

---

## 4. Desktop Runtime Integration (Tauri Bridge)

[`desktop-runtime.ts`](../../frontend/src/lib/desktop-runtime.ts) and [`DesktopRuntimeGate.tsx`](../../frontend/src/components/desktop/DesktopRuntimeGate.tsx) coordinate with the Tauri host when running as a desktop app:

- Detects Tauri via `window.__TAURI__?.core?.invoke` or `window.__TAURI_INTERNALS__?.invoke`.
- Polls `get_backend_status` every `350ms` while `status === "starting"`; once `"ready"`, calls `setDesktopRuntimeConfig(apiBaseUrl, apiToken)` so all API requests target the local sidecar URL and send `X-Desktop-Token`.
- Renders startup progress, error diagnostics, retry (`retry_backend_start`), and quit (`quit_desktop_app`) controls, plus offline / backend-unavailable banners.
- Wraps native desktop IPC commands:
  - Lifecycle & environment: `get_backend_status`, `get_desktop_environment`, `retry_backend_start`, `quit_desktop_app`
  - Backups & restore: `pick_backup_save_path`, `pick_backup_open_path`, `apply_staged_restore`
  - File export & external links: `pick_save_file_path`, `write_saved_file`, `open_external_url`
  - Auth vault & autostart: `load_secure_auth_session`, `save_secure_auth_session`, `clear_secure_auth_session`, `get_autostart_enabled`, `set_autostart_enabled`

---

## 5. Key Feature Modules

- **Interactive PDF Document Editor (`components/pdf-editor/`):** Canvas engine (`canvas-engine.ts`), element renderer, toolbar, properties panel, text/image/shape editors, layer manager, page settings (`A4` / `LETTER` / `LEGAL`, portrait / landscape), and live backend-rendered PDF preview (`PdfLivePreview`).
- **WhatsApp Direct Sharing ([`whatsapp-share.ts`](../../frontend/src/lib/whatsapp-share.ts), `CustomerWhatsAppButton`, `PdfShareActions`):** Normalizes phone numbers (auto-prefixing Brazil country code `55` for 10/11-digit numbers), validates `https://wa.me/<digits>` URLs, applies a `1500ms` duplicate-open cooldown, redacts URLs from error logs, and opens via Tauri `open_external_url` (desktop) or `window.open(..., "_blank", "noopener,noreferrer")` (web).
- **Financial & File Utilities (`lib/`):** `currency.ts`, `format.ts`, `installment-schedule.ts`, `payment-allocation.ts`, `upcoming-payments.ts`, `file-validation.ts`, and `file-saver.ts` (browser download or Tauri native save dialog).
- **Internationalization ([`i18n.tsx`](../../frontend/src/lib/i18n.tsx)):** Supports English (`en`, default) and Brazilian Portuguese (`pt-BR`) via `lib/translations/en.ts` and `lib/translations/pt-BR.ts`, persisted in `localStorage` (`financial_locale`) and synchronized across tabs using `useSyncExternalStore`.

---

## 6. Environment Variables, Local Development & Desktop Export

### 6.1 Environment Variables

Copy [`frontend/.env.example`](../../frontend/.env.example) to `frontend/.env.local` for local web development:

| Variable | Default / Value | Purpose |
| --- | --- | --- |
| `NEXT_PUBLIC_API_BASE_URL` | `http://localhost:8080` | Base URL for backend API calls in web mode (overridden dynamically by `DesktopRuntimeGate` inside Tauri) |
| `NEXT_DESKTOP_EXPORT` | *(unset)* | Set to `true` to enable static export (`output: "export"`, `trailingSlash: true`) to `frontend/out/` |
| `NEXT_DIST_DIR` | `.next` | Optional custom Next.js build output directory |

### 6.2 Commands

Run from `frontend/` (scripts defined in [`frontend/package.json`](../../frontend/package.json)):

```bash
# Install dependencies (Node.js 24)
npm ci

# Local development server (http://localhost:3000)
npm run dev

# Static analysis & tests
npm run lint        # eslint . (flat config in eslint.config.mjs)
npm run typecheck   # tsc --noEmit
npm test            # node --test tests/*.test.mjs

# Production web build & start
npm run build
npm run start

# Static desktop export (outputs to frontend/out/)
npm run build:desktop
```

For desktop packaging automation, use [`scripts/build-frontend.ps1`](../../scripts/build-frontend.ps1) (Windows) or [`scripts/build-frontend.sh`](../../scripts/build-frontend.sh) (Linux/macOS), which run `build:desktop` and verify `frontend/out/index.html` exists.

---

## 7. Testing & CI

### Unit Test Suites (`frontend/tests/`)

**10 test files** executed with Node's native test runner (`npm test`):

- `currency-and-payment-allocation.test.mjs`
- `desktop-and-format.test.mjs`
- `desktop-installer.test.mjs`
- `file-saver.test.mjs`
- `file-validation.test.mjs`
- `installment-schedule.test.mjs`
- `navigation-and-settings.test.mjs`
- `pdf-editor.test.mjs`
- `upcoming-payments.test.mjs`
- `whatsapp-share.test.mjs`

### CI Workflow

[`.github/workflows/frontend.yml`](../../.github/workflows/frontend.yml) installs Node.js using [`frontend/.nvmrc`](../../frontend/.nvmrc), runs `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, restores/saves `.next/cache`, and executes `npm run build`.

---

## Related Files & Documentation

- [Backend Architecture & Developer Guide (`docs/backend/README.md`)](../backend/README.md)
- [Database Architecture & Operations (`docs/database/README.md`)](../database/README.md)
- [Project Overview (`README.md`)](../../README.md)
- [Package Manifest (`frontend/package.json`)](../../frontend/package.json)
- [Next.js Config (`frontend/next.config.ts`)](../../frontend/next.config.ts)
- [ESLint Config (`frontend/eslint.config.mjs`)](../../frontend/eslint.config.mjs)
- [TypeScript Config (`frontend/tsconfig.json`)](../../frontend/tsconfig.json)
- [Frontend Export Scripts (`build-frontend.ps1`)](../../scripts/build-frontend.ps1) / [(`build-frontend.sh`)](../../scripts/build-frontend.sh)
- [Frontend CI Workflow (`.github/workflows/frontend.yml`)](../../.github/workflows/frontend.yml)
