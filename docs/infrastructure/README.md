# Infrastructure, CI/CD & Release Automation

This guide covers the **Financial System** operational layer: containerized PostgreSQL, environment configuration, GitHub Actions CI/CD workflows, security scanning, cross-platform desktop packaging scripts, and local workflow testing tooling.

---

## 1. Directory & File Layout

| Path | Responsibility |
| --- | --- |
| [`Dockerfile.postgres`](../../Dockerfile.postgres) | Hardened two-stage PostgreSQL 17 Alpine image with patched `gosu` |
| [`docker-compose.yml`](../../docker-compose.yml) | Local PostgreSQL service, volume, healthcheck, and init script mount |
| [`infrastructure/database/init/01-database-settings.sql`](../../infrastructure/database/init/01-database-settings.sql) | First-boot database timezone initialization (schema DDL is owned by Flyway) |
| `infrastructure/docker/` | Reserved directory for future container definitions/overrides |
| [`.env.example`](../../.env.example) | Local development environment template (copied to gitignored `.env`) |
| [`.github/workflows/`](../../.github/workflows/) | **10** GitHub Actions workflows (CI orchestrator, reusable checks, desktop release) |
| [`.github/actions/`](../../.github/actions/) | **3** composite setup actions (`setup-java`, `setup-node`, `setup-rust`) |
| [`.github/dependabot.yml`](../../.github/dependabot.yml) | Weekly automated dependency update configuration |
| [`.github/act/`](../../.github/act/) & [`.actrc`](../../.actrc) | Event payloads and flags for running workflows locally with `act` |
| [`.yamllint`](../../.yamllint) | YAML formatting and lint rules for workflows and configs |
| [`scripts/`](../../scripts/) | **11** PowerShell, Bash, and Python scripts for builds, smoke tests, packaging, versioning, and test summaries |

---

## 2. Container & Local Database Infrastructure

### 2.1 Hardened PostgreSQL Image ([`Dockerfile.postgres`](../../Dockerfile.postgres))

Two-stage Docker build:

1. **Stage 1 (`gosu-builder`):** Uses `golang:1.26.12-alpine` to statically compile `gosu` `1.20` (`CGO_ENABLED=0`, `-trimpath -ldflags="-s -w"`) against a patched Go runtime.
2. **Stage 2:** Starts from `postgres:17-alpine3.25`, runs `apk upgrade --no-cache`, installs the compiled binary at `/usr/local/bin/gosu`, and verifies `gosu --version` and `gosu postgres id`.

### 2.2 Docker Compose ([`docker-compose.yml`](../../docker-compose.yml))

Defines the `postgres` service (container `financial-system-postgres`, image `financial-postgres:17-alpine`, `restart: unless-stopped`):

- **Network binding:** Loopback only — `127.0.0.1:${POSTGRES_PORT:-5432}:5432`.
- **Persistence:** Named volume `financial-system-postgres-data` mounted at `/var/lib/postgresql/data`.
- **Timezone:** Sets `TZ=America/Sao_Paulo` and `PGTZ=America/Sao_Paulo`.
- **Initialization:** Read-only mount `./infrastructure/database/init:/docker-entrypoint-initdb.d:ro` runs [`01-database-settings.sql`](../../infrastructure/database/init/01-database-settings.sql) once on initial volume creation to configure the database default timezone to `America/Sao_Paulo`. It creates no schema objects; Flyway manages all migrations.
- **Healthcheck:** `pg_isready -U "${POSTGRES_USER}" -d "${POSTGRES_DB}"` (`interval: 10s`, `timeout: 5s`, `retries: 5`, `start_period: 20s`).

### 2.3 Environment & Quick Commands

Copy [`.env.example`](../../.env.example) to `.env` before starting Compose (`POSTGRES_PASSWORD` is strictly required via `${POSTGRES_PASSWORD:?...}`):

```bash
# Start PostgreSQL and wait until healthy
docker compose up -d --wait postgres

# Inspect status and verify timezone
docker compose ps
docker compose exec -T postgres pg_isready -U finance_user -d finance_db
docker compose exec -T postgres psql -U finance_user -d finance_db -c "SHOW timezone;"

# Stop and remove containers + local data volume (DESTRUCTIVE)
docker compose down -v
```

For schema details, migrations, and SQLite desktop persistence, see [`docs/database/README.md`](../database/README.md).

---

## 3. CI Pipeline Architecture (GitHub Actions)

### 3.1 Orchestration Flow ([`ci.yml`](../../.github/workflows/ci.yml))

Triggered on `push` to `main` and all `pull_request` events, with concurrency group `ci-${{ github.ref }}` (`cancel-in-progress: true`):

```mermaid
flowchart LR
    Trigger["push (main) / pull_request"] --> CI["ci.yml Orchestrator"]
    CI --> Secrets["security-secrets.yml\n(Gitleaks)"]
    CI --> DepReview["security-dependencies.yml\n(PRs only)"]
    CI --> Container["security-container.yml\n(Trivy)"]
    CI --> Backend["backend.yml\n(Java 25, Maven)"]
    CI --> Frontend["frontend.yml\n(Node 24, Next.js)"]
    CI --> Compose["database-compose.yml\n(PostgreSQL health)"]
    CI --> DeskBE["desktop-backend.yml\n(SQLite tests)"]
    CI --> DeskShell["desktop-shell.yml\n(Static export + Tauri 2)"]
    Secrets --> Summary["ci-summary\n(GITHUB_STEP_SUMMARY)"]
    DepReview --> Summary
    Container --> Summary
    Backend --> Summary
    Frontend --> Summary
    Compose --> Summary
    DeskBE --> Summary
    DeskShell --> Summary
```

The `ci-summary` job runs with `if: always()`, writes a Markdown status table to `GITHUB_STEP_SUMMARY`, and fails the pipeline if any required job fails (`dependency-review` is allowed to skip outside `pull_request` events).

### 3.2 Workflows Summary (10 Files)

| Workflow | Trigger | What It Checks / Does |
| --- | --- | --- |
| [`ci.yml`](../../.github/workflows/ci.yml) | `push` (`main`), `pull_request` | Orchestrates all 8 reusable CI workflows and aggregates results in `ci-summary` |
| [`security-secrets.yml`](../../.github/workflows/security-secrets.yml) | `workflow_call` | Scans full git history with `gitleaks/gitleaks-action@v2` (or `zricethezav/gitleaks:latest` via Docker when `ACT=true`) |
| [`security-dependencies.yml`](../../.github/workflows/security-dependencies.yml) | `workflow_call` (PRs) | Runs `actions/dependency-review-action@v4` failing on `high` severity |
| [`security-container.yml`](../../.github/workflows/security-container.yml) | `workflow_call` | Builds `Dockerfile.postgres` (`--pull --no-cache`) and scans with `aquasecurity/trivy-action@v0.36.0` (`CRITICAL,HIGH`, `ignore-unfixed: true`, `exit-code: '1'`) |
| [`backend.yml`](../../.github/workflows/backend.yml) | `workflow_call` | Java 25, normalizes `mvnw`, runs `./mvnw -B -ntp verify` (with Testcontainers overrides when `ACT=true`), summarizes results via `scripts/summarize_maven_tests.py`, uploads reports on failure |
| [`frontend.yml`](../../.github/workflows/frontend.yml) | `workflow_call` | Node 24 (`frontend/.nvmrc`), `npm ci`, `npm run lint`, `npm run typecheck`, `npm test`, `.next/cache` caching, `npm run build` |
| [`database-compose.yml`](../../.github/workflows/database-compose.yml) | `workflow_call` | Copies `.env.example` → `.env`, runs `docker compose up -d --wait --wait-timeout 90 postgres`, checks `pg_isready` and `SHOW timezone;`, tears down with `docker compose down -v` |
| [`desktop-backend.yml`](../../.github/workflows/desktop-backend.yml) | `workflow_call` | Java 25 targeted Maven test run for SQLite schema, masking, first-run setup, backup, and desktop lifecycle tests |
| [`desktop-shell.yml`](../../.github/workflows/desktop-shell.yml) | `workflow_call` | Node 24 + Rust stable + Linux GTK/WebKit2GTK libs; runs frontend tests, `npm run build:desktop`, desktop `npm ci`, and `cargo test --manifest-path src-tauri/Cargo.toml` |
| [`desktop-release.yml`](../../.github/workflows/desktop-release.yml) | Tag `v*.*.*`, `workflow_dispatch` | Builds installers across 4 OS/arch targets, smoke-tests bundled backends, generates SHA-256 checksums, and creates a draft GitHub Release |

### 3.3 Composite Actions (3 Files)

| Action | Purpose |
| --- | --- |
| [`setup-java`](../../.github/actions/setup-java/action.yml) | Installs Temurin Java (default `25`) with Maven dependency caching |
| [`setup-node`](../../.github/actions/setup-node/action.yml) | Installs Node.js from `node-version-file` with npm dependency caching |
| [`setup-rust`](../../.github/actions/setup-rust/action.yml) | Installs the stable Rust toolchain via `dtolnay/rust-toolchain@stable` |

---

## 4. Desktop Release Pipeline ([`desktop-release.yml`](../../.github/workflows/desktop-release.yml))

Triggered by pushing a semantic version tag (`v*.*.*`) or manually via `workflow_dispatch` (optional `publish_release` boolean input).

### 4.1 Build Matrix (`fail-fast: false`)

| Target | Runner | Rust Target | Bundles / Outputs |
| --- | --- | --- | --- |
| `windows-x64` | `windows-latest` | `x86_64-pc-windows-msvc` | `--bundles nsis` (`.exe`) |
| `linux-x64` | `ubuntu-22.04` | `x86_64-unknown-linux-gnu` | `--bundles deb,appimage` (`.deb`, `.AppImage`) |
| `macos-arm64` | `macos-14` | `aarch64-apple-darwin` | `--bundles dmg,app` (`.dmg`, `.app.tar.gz`) |
| `macos-x64` | `macos-15-intel` | `x86_64-apple-darwin` | `--bundles dmg,app` (`.dmg`, `.app.tar.gz`) |

### 4.2 Release Stages

1. Verify frontend tests and build static export (`./scripts/build-frontend.sh`).
2. Package Spring Boot JAR and trimmed `jlink` Java 25 runtime (`build-backend.ps1` / `.sh`).
3. Run bundled backend smoke test (`smoke-test-desktop.ps1` / `.sh`).
4. Install desktop dependencies and run Rust unit tests (`cargo test --manifest-path src-tauri/Cargo.toml`).
5. Build the Tauri installer (optionally signing/notarizing macOS artifacts using repository secrets: `APPLE_CERTIFICATE`, `APPLE_CERTIFICATE_PASSWORD`, `APPLE_SIGNING_IDENTITY`, `APPLE_ID`, `APPLE_PASSWORD`, `APPLE_TEAM_ID`).
6. Stage installers + per-target `SHA256SUMS-<target>.txt` and upload artifacts.
7. **`publish-draft-release`:** Merges checksums into `SHA256SUMS.txt` and creates a **draft** GitHub Release with `softprops/action-gh-release@v2`.

> **Note:** `publish-draft-release` reads release notes from `body_path: docs/RELEASE-NOTES-DESKTOP.md`. Ensure that file exists on the tagged commit before triggering a release publication.

### 4.3 Windows NSIS Installer Behavior

The Windows NSIS installer (`installMode: "currentUser"`, no `installerHooks` in [`tauri.conf.json`](../../desktop/src-tauri/tauri.conf.json)) does not check whether Financial System is running and does not block installation based on its process. Updates and reinstallations replace application files only; the database, settings, configuration, backups, and user-generated files remain at `%LOCALAPPDATA%\br.com.financial.desktop` and are never removed by the installer or uninstaller. Reinstalling for the same Windows user reuses the existing database, and any pending backward-compatible Flyway migrations run at startup.

---

## 5. Automation Scripts (`scripts/`)

All **11 scripts** provide cross-platform PowerShell (Windows) and Bash (Linux/macOS) parity plus a Python test-report summarizer:

| Script(s) | Purpose |
| --- | --- |
| [`build-frontend.ps1`](../../scripts/build-frontend.ps1) / [`build-frontend.sh`](../../scripts/build-frontend.sh) | Builds the static Next.js desktop export (`NEXT_DESKTOP_EXPORT=true`) and verifies `frontend/out/index.html` |
| [`build-backend.ps1`](../../scripts/build-backend.ps1) / [`build-backend.sh`](../../scripts/build-backend.sh) | Packages `desktop/src-tauri/resources/backend/financial-backend.jar`, optionally prepares gitignored `bootstrap.env` if admin bootstrap env vars are enabled, and builds a trimmed Java 25 JRE via `jlink` in `desktop/src-tauri/resources/jre/` |
| [`smoke-test-desktop.ps1`](../../scripts/smoke-test-desktop.ps1) / [`smoke-test-desktop.sh`](../../scripts/smoke-test-desktop.sh) | Boots the bundled JAR with the bundled `jlink` JRE against a temp SQLite DB on an ephemeral loopback port; checks `/actuator/health`, `401` without `X-Desktop-Token`, `/api/desktop/status`, first-run setup + duplicate `409`, backup create & inspect, and graceful `/api/desktop/shutdown` (`202`, exit within `15s`) |
| [`package-desktop.ps1`](../../scripts/package-desktop.ps1) / [`package-desktop.sh`](../../scripts/package-desktop.sh) | Runs `build-frontend`, `build-backend`, and `npm run tauri -- build` (`-DebugBuild` supported on PowerShell; builds `nsis` bundle on Windows) |
| [`set-version.ps1`](../../scripts/set-version.ps1) / [`set-version.sh`](../../scripts/set-version.sh) | Synchronizes SemVer `X.Y.Z` across `desktop/package.json`, `desktop/src-tauri/tauri.conf.json`, `frontend/package.json`, `desktop/src-tauri/Cargo.toml`, and `backend/src/main/resources/application-desktop.yml` |
| [`summarize_maven_tests.py`](../../scripts/summarize_maven_tests.py) | Parses Maven surefire/failsafe XML reports to emit CI job summaries |

---

## 6. Dependency Updates, Linting & Local CI Testing

- **Dependabot ([`.github/dependabot.yml`](../../.github/dependabot.yml)):** Weekly update checks for:
  - `github-actions` (`/`)
  - `maven` (`/backend`)
  - `npm` (`/frontend`)
- **YAML Linting ([`.yamllint`](../../.yamllint)):** Enforces Unix LF line endings, 2-space indentation, explicit `---` document start, max line length `100`, strict truthy values (`true` / `false` / `on` / `off`), and disallows trailing spaces and duplicate keys.
- **Local CI with `act` ([`.actrc`](../../.actrc), [`.github/act/push.json`](../../.github/act/push.json), [`.github/act/act-event.json`](../../.github/act/act-event.json)):**
  - Configured with `--use-new-action-cache` and `--pull=false`.
  - Workflows detect `env.ACT == 'true'` to set `TESTCONTAINERS_RYUK_DISABLED=true` / `TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal` in `backend.yml` and switch Gitleaks to Docker execution in `security-secrets.yml`.

---

## Related Files & Documentation

- [Database Architecture & Operations (`docs/database/README.md`)](../database/README.md)
- [Backend Architecture & Developer Guide (`docs/backend/README.md`)](../backend/README.md)
- [Frontend Architecture & Developer Guide (`docs/frontend/README.md`)](../frontend/README.md)
- [Project Overview (`README.md`)](../../README.md)
- [PostgreSQL Dockerfile (`Dockerfile.postgres`)](../../Dockerfile.postgres)
- [Docker Compose (`docker-compose.yml`)](../../docker-compose.yml)
- [Environment Template (`.env.example`)](../../.env.example)
- [CI Orchestrator (`.github/workflows/ci.yml`)](../../.github/workflows/ci.yml)
- [Desktop Release Workflow (`.github/workflows/desktop-release.yml`)](../../.github/workflows/desktop-release.yml)
- [Dependabot Config (`.github/dependabot.yml`)](../../.github/dependabot.yml)
- [YAML Lint Config (`.yamllint`)](../../.yamllint)
- [`act` Config (`.actrc`)](../../.actrc)
