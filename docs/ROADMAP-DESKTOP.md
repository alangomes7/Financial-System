# Financial System --- Desktop Edition

## Product Goal

Deliver a simple, installable, cross-platform desktop application that
people can use without technical knowledge or an internet connection.

The desktop edition reuses the existing **Next.js + Spring Boot**
application and stores each installation's data locally. Each computer
has an independent database; there is no automatic synchronization
between computers.

### User experience principles

-   **Install and open:** users should not need to install Node.js,
    Java, PostgreSQL, Docker, or developer tools.
-   **No terminal commands:** installation, startup, shutdown, backups,
    and updates must happen through graphical interfaces or
    automatically.
-   **Offline-first:** core financial workflows must work without
    internet access.
-   **Safe by default:** never delete business data during upgrades or
    ordinary uninstallation.
-   **Clear feedback:** show understandable startup, error, backup, and
    update messages.
-   **Consistent experience:** preserve the existing Financial System
    interface and business rules.

## 1. Target Architecture

  -----------------------------------------------------------------------
  Layer                   Technology              Responsibility
  ----------------------- ----------------------- -----------------------
  Desktop shell           Tauri 2                 Native window,
                                                  installer, lifecycle,
                                                  OS integration

  Frontend                Next.js, React,         User interface, forms,
                          TypeScript              dashboards

  Backend                 Spring Boot             Business rules,
                                                  validation, REST API

  Desktop database        SQLite                  Independent local
                                                  persistence

  Web database            PostgreSQL 17           Existing SaaS
                                                  deployment

  Migrations              Flyway                  Database schema
                                                  versioning

  Runtime                 Bundled Java runtime    Run Spring Boot without
                                                  requiring Java
                                                  installation

  CI/CD                   GitHub Actions          Build platform-specific
                                                  installers
  -----------------------------------------------------------------------

### Runtime flow

1.  User opens Financial System from the desktop shortcut.
2.  Tauri resolves the application's local data directory.
3.  Tauri starts the bundled Spring Boot backend.
4.  Spring Boot opens the local SQLite database and applies pending
    migrations.
5.  Tauri waits for a backend health check.
6.  The desktop window displays the application.
7.  When the user exits, the backend shuts down gracefully.

The backend must listen only on `127.0.0.1`, not on the local network.

## 2. Editions and Database Strategy

Maintain two deployment editions while sharing as much application code
as possible.

### Web / SaaS edition

-   Next.js frontend.
-   Spring Boot backend.
-   PostgreSQL 17.
-   Hosted deployment and online access.

### Desktop edition

-   Tauri desktop shell.
-   Static Next.js frontend assets.
-   Spring Boot backend running locally.
-   SQLite database stored on the user's computer.
-   Internet is not required for core financial operations.

### Database portability requirements

Before adopting SQLite, audit the current backend for
PostgreSQL-specific behavior:

-   Native SQL and PostgreSQL-specific operators.
-   `JSONB` usage.
-   UUID and sequence generation.
-   Database-specific column types.
-   Pagination and sorting queries.
-   Constraints, indexes, and transaction behavior.
-   Hibernate dialect compatibility.

Use a shared domain/service layer where practical, but maintain
database-specific migrations and configuration where necessary.

Suggested migration layout:

``` text
backend/src/main/resources/db/
├── migration/
│   ├── postgresql/
│   └── sqlite/
```

Do not assume PostgreSQL migrations can run unchanged on SQLite. Keep
`ddl-auto` set to `validate` or an equivalent controlled strategy in
production; Flyway should own schema changes.

## 3. Repository Structure

``` text
Financial-System/
├── frontend/
│   ├── src/
│   ├── public/
│   ├── next.config.ts
│   └── package.json
│
├── backend/
│   ├── src/main/java/
│   ├── src/main/resources/
│   └── pom.xml
│
├── desktop/
│   └── src-tauri/
│       ├── src/
│       ├── capabilities/
│       ├── binaries/
│       ├── icons/
│       └── tauri.conf.json
│
├── scripts/
│   ├── build-frontend
│   ├── build-backend
│   └── package-desktop
│
└── README.md
```

Adjust this structure to match the existing repository rather than
moving files unnecessarily.

## 4. User Experience Requirements

The desktop edition should feel like a normal desktop program, not a
development environment.

### First launch

-   Open a welcome screen with the product name and a short explanation.
-   Initialize the local database automatically.
-   Guide the user through initial company configuration and account
    setup.
-   Do not ask the user to configure ports, database URLs, Java, or
    environment variables.
-   Display a clear message if initialization fails, with a safe retry
    or support path.

### Normal launch

-   Start the backend automatically.
-   Display a brief loading state while the backend becomes ready.
-   Open the dashboard only after the health check succeeds.
-   If startup fails, show a human-readable error and a way to view
    diagnostic details.
-   Do not expose a terminal window.

### Exit

-   Provide a normal Exit action.
-   Stop scheduled tasks and background work safely.
-   Shut down Spring Boot gracefully.
-   Ensure database writes are completed before closing.

### Data and privacy

-   Store the database in the operating system's application-data
    directory, not inside the installation folder.
-   Keep each computer's data independent.
-   Never transmit financial data without an explicit feature and user
    action.
-   Protect local API access with a per-installation secret or secure
    local authentication mechanism.
-   Do not expose backend credentials or secrets in frontend code or
    logs.

## 5. Local Data, Backup, and Restore

Suggested data location, resolved through Tauri's application-data APIs:

  Operating system   Typical location
  ------------------ --------------------------------------------------
  Windows            `%LOCALAPPDATA%/FinancialSystem/`
  Linux              `~/.local/share/financial-system/`
  macOS              `~/Library/Application Support/FinancialSystem/`

Suggested contents:

``` text
FinancialSystem/
├── database/
│   └── financial.db
├── backups/
├── logs/
└── config/
```

### Required backup behavior

-   Provide a visible **Back up data** action in application settings.
-   Let the user choose a destination for the backup.
-   Use a SQLite-safe backup approach that accounts for WAL/journal
    state.
-   Include a timestamp and application/schema version in backup
    metadata.
-   Provide a guided restore flow with a confirmation step.
-   Create a safety backup before restoring or applying risky
    migrations.
-   Never overwrite the only copy of the user's data.

### Uninstallation

-   Clearly explain that uninstalling the program does not necessarily
    remove user data.
-   Offer a separate, explicit data-removal option.
-   Never silently delete the database or backups.

## 6. Offline and Online Features

  -----------------------------------------------------------------------
  Feature                             Offline availability
  ----------------------------------- -----------------------------------
  Customers and products              Yes

  Sales and installments              Yes

  Partial payments                    Yes

  Payment methods                     Yes

  Inventory deduction                 Yes

  Income and expenses                 Yes

  Financial reports                   Yes

  PDF generation                      Yes, if implemented locally

  Manual reminders                    Yes

  Automatic local reminders           Yes, while the application is
                                      running

  WhatsApp messaging                  No; internet and provider access
                                      required

  Application updates                 No; internet required

  Cloud synchronization               Not included in this
                                      independent-installation edition
  -----------------------------------------------------------------------

Important: scheduled reminders cannot run while the application is fully
closed unless a separate operating-system background service is
implemented. Decide whether reminders should run only while the app is
open or whether a background service is a product requirement.

## 7. Development Roadmap

### Phase 1 --- Audit and desktop foundation

-   [x] Review the existing Next.js application for server-dependent
    features.
-   [x] Review Spring Boot for PostgreSQL-specific SQL and types.
-   [x] Identify all external services and internet dependencies.
-   [x] Define supported OS and CPU targets.
-   [x] Create the `desktop/` Tauri 2 project.
-   [x] Define desktop-specific configuration without disrupting SaaS.
-   [x] Document first-launch and shutdown behavior.

**Acceptance criteria:** the desktop shell opens a basic window on the
development machine, and the existing web edition still works.

### Phase 2 --- Database portability

-   [x] Add and validate SQLite JDBC support.
-   [x] Select and test a Hibernate-compatible SQLite dialect.
-   [x] Configure a separate Spring `desktop` profile.
-   [x] Create SQLite Flyway migrations.
-   [x] Preserve PostgreSQL migrations for the SaaS edition.
-   [x] Audit UUID, decimal, date/time, JSON, and generated-ID behavior.
-   [x] Test repository queries and constraints.
-   [x] Test transaction boundaries for sales, installments, and stock
    deduction.
-   [x] Test database creation and migration from an empty installation.

**Acceptance criteria:** core business workflows pass automated tests
against SQLite without changing their expected results.

### Phase 3 --- Backend packaging and lifecycle

-   [x] Add a health-check endpoint.
-   [x] Bind the desktop backend to `127.0.0.1`.
-   [x] Select a free local port safely and communicate it to the
    frontend.
-   [x] Generate a platform-specific Java runtime image.
-   [x] Package the Spring Boot application as a Tauri sidecar or
    controlled bundled process.
-   [x] Start the backend automatically.
-   [x] Wait for readiness before showing the main interface.
-   [x] Handle startup failures and port conflicts.
-   [x] Implement graceful shutdown.
-   [x] Prevent multiple unintended backend instances.

**Acceptance criteria:** a user can open and close the desktop shell
without manually starting Java or Spring Boot.

### Phase 4 --- Frontend desktop compatibility

-   [x] Configure Next.js static export where compatible.
-   [x] Audit Server Actions, SSR, API routes, middleware/proxy, and
    dynamic routes.
-   [x] Replace server-dependent behavior with Spring Boot API calls
    where needed.
-   [x] Configure local API discovery and authentication.
-   [x] Verify routing, refresh behavior, assets, fonts, and icons.
-   [x] Verify PDF generation and file downloads.
-   [x] Verify responsive layouts at common desktop window sizes.
-   [x] Add clear offline and backend-unavailable states.

**Acceptance criteria:** all core screens work from locally bundled
frontend assets without a Next.js server.

### Phase 5 --- First-run experience and data safety

-   [x] Implement welcome and first-run setup.
-   [x] Create the local database automatically.
-   [x] Guide the user through company and account setup.
-   [x] Add backup and restore screens.
-   [x] Add migration preflight checks and recovery behavior.
-   [x] Configure logs that avoid passwords, tokens, and sensitive
    financial data.
-   [x] Verify that application upgrades preserve user data.
-   [x] Verify uninstall behavior and data-retention messaging.

**Acceptance criteria:** a non-technical user can install, configure,
use, back up, and restore the application without terminal commands.

### Phase 6 --- Windows installer and pilot release

-   [x] Build the Windows x64 backend runtime.
-   [x] Build the static frontend.
-   [x] Build the Tauri installer.
-   [x] Add application icon, product metadata, and shortcuts.
-   [ ] Test on a clean Windows machine without Node.js, Java, or
    PostgreSQL. *(Clean-PATH release smoke test passed locally; separate
    clean-VM pilot checklist in `docs/DESKTOP-RELEASE.md`.)*
-   [x] Test first launch, restart, shutdown, and offline operation.
-   [x] Test backup and restore.
-   [ ] Test upgrades from an earlier desktop version. *(Two-version
    installer upgrade steps documented in `docs/DESKTOP-RELEASE.md`.)*
-   [ ] Sign the installer for production distribution where
    appropriate. *(Authenticode signing steps documented in
    `docs/DESKTOP-RELEASE.md`.)*

**Acceptance criteria:** a user downloads one installer, installs the
application, and starts working without developer assistance.

### Phase 7 --- Linux and macOS

-   [ ] Build Linux x64 packages. *(Configured in `tauri.conf.json`,
    `scripts/package-desktop.sh`, and `.github/workflows/desktop-release.yml`;
    requires Linux runner to execute.)*
-   [ ] Test required WebKit/system dependencies. *(Declared in `bundle.linux.deb`
    and installed in CI workflows; requires Linux runner to execute.)*
-   [ ] Build macOS ARM64 packages. *(Configured in `scripts/package-desktop.sh`
    and `.github/workflows/desktop-release.yml`; requires macOS runner to execute.)*
-   [ ] Build macOS x64 packages if required. *(Configured in
    `.github/workflows/desktop-release.yml`; requires macOS Intel runner to execute.)*
-   [x] Configure macOS signing and notarization. *(Hardened Runtime
    `macos/Entitlements.plist` and signing/notarization secrets wired in
    `.github/workflows/desktop-release.yml`.)*
-   [ ] Test application-data paths and permissions. *(Unix `0o700`/`0o600`
    permission hardening implemented in `backend.rs`; requires Linux/macOS
    runner to verify on target OS.)*
-   [ ] Test runtime startup and shutdown on each OS. *(`scripts/smoke-test-desktop.sh`
    runs in CI for Linux/macOS; Windows verified locally.)*
-   [ ] Publish platform-specific installers. *(Draft GitHub Release job
    configured on `v*.*.*` tags in `.github/workflows/desktop-release.yml`.)*

**Acceptance criteria:** each supported platform has a tested native
installer and documented minimum system requirements.

### Phase 8 --- Release engineering and maintenance

-   [x] Automate builds with GitHub Actions.
-   [x] Add automated backend and frontend tests.
-   [x] Add desktop smoke tests.
-   [x] Define application versioning.
-   [x] Define database migration compatibility policy.
-   [ ] Implement signed update distribution if automatic updates are
    introduced. *(Signed update strategy documented in `docs/DESKTOP-RELEASE.md`
    for future implementation.)*
-   [x] Document backup, restore, upgrade, and recovery procedures.
-   [x] Publish release notes and troubleshooting guidance.

**Acceptance criteria:** releases are reproducible, versioned, tested,
and can be installed without losing existing user data.

## 8. Definition of Done

The desktop edition is ready for general users when:

-   [x] A non-technical user can install it without developer tools.
-   [x] The application starts its backend automatically.
-   [x] Core operations work without internet access.
-   [x] Each installation has an independent local database.
-   [x] Sales, partial payments, and inventory updates are
    transactionally correct.
-   [x] Closing and reopening the app preserves data.
-   [x] Backup and restore work and are understandable.
-   [x] Upgrades preserve existing data.
-   [x] Errors are presented in plain language.
-   [x] Uninstallation does not silently delete business data.
-   [ ] Each advertised operating system has passed clean-machine
    testing. *(Windows clean-PATH runtime verified locally; clean-VM/Linux/macOS
    checks ready via CI and `docs/DESKTOP-RELEASE.md`.)*

## 9. Explicitly Out of Scope for the First Desktop Release

-   Automatic synchronization between computers.
-   Shared LAN database access.
-   Cloud accounts or multi-device synchronization.
-   Offline WhatsApp delivery.
-   A separate native rewrite of the user interface.
-   Replacing the existing SaaS deployment.

These can be considered later as separate product capabilities.

## 10. Official Documentation

-   [Tauri 2](https://v2.tauri.app/)
-   [Tauri sidecars](https://v2.tauri.app/develop/sidecar/)
-   [Next.js static
    exports](https://nextjs.org/docs/app/guides/static-exports)
-   [Spring Boot](https://docs.spring.io/spring-boot/)
-   [SQLite](https://sqlite.org/docs.html)
-   [Flyway database
    support](https://documentation.red-gate.com/flyway/reference/database-driver-reference)
-   [GitHub Actions](https://docs.github.com/actions)

------------------------------------------------------------------------

**Product principle:** The technology should be invisible to the user.
They should see one familiar desktop application, not a collection of
servers, databases, runtimes, and configuration files.
