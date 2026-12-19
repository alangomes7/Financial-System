# Financial System --- Desktop Architecture & Phase 1 Audit

This document records the Phase 1 architectural audit, platform targets, lifecycle specification, and database portability strategy for the Desktop Edition of Financial System (`docs/ROADMAP-DESKTOP.md`).

---

## 1. Frontend Audit (Next.js 15.2.4 / React 19)

| Area | Current State | Desktop / Static Export Impact |
| :--- | :--- | :--- |
| Rendering model | All 17 App Router pages (`frontend/src/app/**`) use `"use client"`. | Compatible with Next.js static export (`output: "export"`). |
| Server Actions | None (`"use server"` is not used anywhere). | No server runtime dependency. |
| API routes & middleware | No `app/api/**` routes and no `middleware.ts` / `proxy.ts`. | No Next.js server endpoints to migrate. |
| Images & fonts | `next.config.ts` sets `images: { unoptimized: true }`. No `next/font` remote font downloads or external font CDNs in `layout.tsx` or `globals.css`. | Offline-safe out of the box. |
| Dynamic route segments | Two dynamic routes exist: `frontend/src/app/customers/[id]/page.tsx` and `frontend/src/app/sales/[id]/page.tsx`. | In Phase 4, migrate to static-export-compatible query routes (`/customers/detail?id=...` and `/sales/detail?id=...`) wrapped in `<Suspense>`, avoiding `generateStaticParams` issues for runtime-created UUIDs. |
| API discovery & auth | `frontend/src/lib/api-client.ts` resolves `process.env.NEXT_PUBLIC_API_BASE_URL \|\| "http://localhost:8080"` at build time and stores JWTs in `localStorage`. | In Phase 4, add runtime local API discovery via Tauri IPC (dynamic `127.0.0.1:<port>` + per-installation local secret header) while preserving `NEXT_PUBLIC_API_BASE_URL` for the Web/SaaS edition. |

---

## 2. Backend Audit (Spring Boot 4.1.3 / Hibernate 7.4.15 / Flyway 12.4.0 / Java 25)

### PostgreSQL-Specific Features & Portability Findings

1. **Column types & JPA entities**:
   - No `JSONB`, PostgreSQL array columns, native PostgreSQL `ENUM` types, database `SEQUENCE` objects, or `tsvector` full-text search columns exist.
   - All primary keys are `UUID` generated in Java `@PrePersist` (`UUID.randomUUID()`).
   - Enums use `@Enumerated(EnumType.STRING)` stored in `VARCHAR` columns.
   - Monetary amounts use `BigDecimal` mapped to `NUMERIC(12, 2)`.
   - Timestamps use `java.time.Instant`; calendar dates use `java.time.LocalDate`.
2. **Queries & Specifications**:
   - All repositories except one use Spring Data derived queries, JPQL, or `JpaSpecificationExecutor`.
   - `ReminderRepository.findDueOrRetryableReminderIds` previously used a PostgreSQL/SQL native query with `LIMIT :batchSize`; converted to portable JPQL with `Pageable` (`PageRequest.of(0, batchSize)`).
3. **Locking & Concurrency**:
   - `InstallmentRepository`, `PaymentRepository`, `ProductRepository`, `ReminderRepository`, and `SaleRepository` use `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE` on PostgreSQL).
   - Under Hibernate 7 `SQLiteDialect`, `LockModeType.PESSIMISTIC_WRITE` is a no-op (SQLite locks at the database level rather than row level).
   - Desktop SQLite runs with `journal_mode=WAL`, `busy_timeout=10000`, `PRAGMA foreign_keys = ON`, and a bounded Hikari pool (`maximum-pool-size: 4`) so nested `Propagation.REQUIRES_NEW` transactions (such as `NotificationService.processReminder`) do not deadlock on single-connection pools.
4. **DDL & Migrations**:
   - PostgreSQL migrations remain untouched under `classpath:db/migration/postgresql` (`V1` through `V19`).
   - SQLite uses dedicated Flyway migrations under `classpath:db/migration/sqlite` (`V1__initial_sqlite_schema.sql`, `V2__add_file_storage_metadata.sql`, `V3__create_reservations.sql`, `V4__add_sale_payment_day.sql`, `V5__add_transaction_and_reservation_installment_numbering.sql`, `V6__add_company_branding.sql`, `V7__add_company_identification_fields.sql`):
     - `UUID` -> `VARCHAR(36)` (paired with `hibernate.type.preferred_uuid_jdbc_type: VARCHAR`)
     - `TIMESTAMPTZ` -> `TIMESTAMP`, `DEFAULT NOW()` -> `DEFAULT CURRENT_TIMESTAMP`
     - `char_length(...)` -> `length(...)`
     - Foreign keys declared inline inside `CREATE TABLE` (`sales` created before `stock_movements`, avoiding PostgreSQL `ALTER TABLE ... ADD CONSTRAINT`)
     - `sale_items` subtotal check uses `CHECK (ROUND(subtotal, 2) = ROUND(quantity * unit_price, 2))` to avoid binary floating-point rounding false negatives on decimal prices
     - Preserves all composite `(company_id, id)` tenant foreign keys, `CHECK` constraints, partial indexes (`WHERE ...`), and case-insensitive `LOWER(email)` unique indexes.
   - `spring.jpa.hibernate.ddl-auto: validate` stays enabled on both PostgreSQL and SQLite.

---

## 3. External Services & Internet Dependencies

| Dependency | Usage | Offline Desktop Behavior |
| :--- | :--- | :--- |
| Meta WhatsApp Cloud API (`https://graph.facebook.com`) & webhooks | Sending automated/manual WhatsApp messages and receiving delivery webhooks. | Requires internet and Meta account credentials. Disabled/optional offline; desktop supports `EXTERNAL` and `MOCK` reminder workflows locally. |
| Scheduled local reminders | `ReminderScheduler` polls due reminders and generates automatic reminders. | **Runs only while the desktop application is open** (no OS background service/daemon in v1). |
| Application updates (future) | Downloading signed installers/updates. | Requires internet; core financial workflows never require internet. |

---

## 4. Supported OS & CPU Targets

- **Primary pilot target (Phase 6)**:
  - **Windows 10 / 11 (`x86_64`)** using Microsoft Edge WebView2 and bundled Java 25 runtime image (`jlink`).
- **Secondary targets (Phase 7)**:
  - **Linux (`x86_64`)** using WebKitGTK (`.AppImage` / `.deb`).
  - **macOS (`aarch64` Apple Silicon; optional `x86_64`)** using WKWebView (`.dmg` / `.app`).

---

## 5. Desktop Data Layout & Lifecycle Specification

### Application Data Directory

Resolved via Tauri's `app_local_data_dir`:
- **Windows**: `%LOCALAPPDATA%\FinancialSystem\` (via identifier `br.com.financial.desktop` or product data dir)
- **Linux**: `~/.local/share/financial-system/`
- **macOS**: `~/Library/Application Support/FinancialSystem/`

Subdirectories:
- `database/` --- `financial.db` (+ `-wal` / `-shm` when open)
- `backups/` --- timestamped SQLite-safe backups and safety snapshots
- `logs/` --- rotated desktop & backend diagnostic logs (redacting passwords, tokens, and secrets)
- `config/` --- local installation metadata/config (`secrets.json`, `preferences.json` storing `lastSaveDir`)
- `storage/` --- persistent local file storage (`APP_STORAGE_LOCAL_BASE_DIR`) partitioned by `{companyId}/{category}/` for customer profile photos and reminder attachments

### Native File Save As & Browser Download Behavior

1. **Desktop (Tauri 2 — Windows, Linux, macOS)**:
   - All downloads and exports invoke `saveDownloadedFile` (`frontend/src/lib/file-saver.ts`), which opens the OS native Save As dialog via `pick_save_file_path` (`tauri_plugin_dialog`) before fetching or generating binary payloads.
   - Initial directory defaults to `lastSaveDir` from `config/preferences.json` when available, falling back to the OS Downloads/Documents/Home folder.
   - File type filters and extensions (`.pdf`, `.csv`, `.xlsx`, `.jpg`, `.png`, etc.) are applied automatically; if the user omits an extension and an implicit extension is appended onto an existing path, it disambiguates with `name (1).ext` to prevent unprompted overwrites.
   - Cancelling the dialog aborts immediately without fetching or writing a file.
   - Confirmed files are written atomically via `write_saved_file` (temp sibling write + `sync_all` + rename) and update `lastSaveDir`.
2. **Web Browser**:
   - Uses `window.showSaveFilePicker` in supported secure contexts (cancelling via `AbortError` before fetching) and falls back cleanly to standard `<a download>` anchor downloads elsewhere.

### First-Launch, Normal Launch & Shutdown Behavior

1. **First launch**:
   - Tauri resolves the local data directory and creates `database/`, `backups/`, `logs/`, `config/`, and `storage/`.
   - Tauri selects a free loopback port on `127.0.0.1` and starts the bundled Spring Boot backend with `--spring.profiles.active=desktop`.
   - Spring Boot creates the database directory if absent, opens SQLite in WAL mode, and applies Flyway migrations (`classpath:db/migration/sqlite`).
   - Once `/actuator/health` reports `UP`, the desktop window opens. If no company is initialized yet, the UI guides the user through company and account setup without asking for ports, DB URLs, or Java paths.
2. **Normal launch**:
   - Tauri displays a loading/splash state while spawning the backend on `127.0.0.1:<port>` and polling `/actuator/health`.
   - Opens the application directly on the main dashboard/login screen; surfaces human-readable diagnostics on startup failure.
3. **Graceful shutdown**:
   - On window close or Exit, Tauri signals Spring Boot graceful shutdown (`server.shutdown: graceful`, `spring.lifecycle.timeout-per-shutdown-phase: 15s`), stops background schedulers, waits for SQLite writes/WAL flush, and terminates the child process cleanly without leaving orphan processes or terminal windows.
