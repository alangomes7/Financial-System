# Financial System Desktop --- Release Engineering, Policies & Operations

## 1. Minimum System Requirements

| Platform | Architecture | OS Version | Runtime / System Dependencies | Disk & Memory |
| :--- | :--- | :--- | :--- | :--- |
| **Windows** | `x86_64` | Windows 10 (1809+) or Windows 11 | Microsoft Edge WebView2 Runtime (built into Windows 11; installed automatically by NSIS on Windows 10 if needed) | 512 MB RAM free, 350 MB disk |
| **Linux** | `x86_64` | Ubuntu 22.04+ / Debian 12+ / Fedora 39+ | `libwebkit2gtk-4.1-0`, `libgtk-3-0`, `libayatana-appindicator3-1` (declared in `.deb` metadata; AppImage uses host WebKitGTK/GTK3) | 512 MB RAM free, 350 MB disk |
| **macOS** | `aarch64` (Apple Silicon) & `x86_64` | macOS 11.0 (Big Sur) or newer | Native WKWebView (built into macOS); Java 25 runtime is bundled inside the `.app` | 512 MB RAM free, 350 MB disk |

No host Node.js, Java, PostgreSQL, or Docker installation is required on user machines.

---

## 2. Building Platform Installers

### Windows (`x86_64`)
```powershell
.\scripts\package-desktop.ps1
```
Output: `desktop/src-tauri/target/release/bundle/nsis/Financial System_<version>_x64-setup.exe`.
The installer does not check whether Financial System is running and does not
block installation based on its process. Updates and reinstallations replace
application files only. The database, settings, configuration, backups, and
user-generated files remain at `%LOCALAPPDATA%\br.com.financial.desktop` and are
never removed by the installer or uninstaller. Reinstalling for the same Windows
user reuses the existing database, and any pending backward-compatible Flyway
migrations run at startup.

### Linux (`x86_64`)
```bash
sudo apt-get install -y libwebkit2gtk-4.1-dev libappindicator3-dev librsvg2-dev libgtk-3-dev patchelf libssl-dev
./scripts/package-desktop.sh
```
Outputs: `.deb` and `.AppImage` under `desktop/src-tauri/target/release/bundle/`.

### macOS (`aarch64` / `x86_64`)
```bash
./scripts/package-desktop.sh --target aarch64-apple-darwin
# or for Intel macOS:
./scripts/package-desktop.sh --target x86_64-apple-darwin
```
Outputs: `.dmg` and `.app` under `desktop/src-tauri/target/release/bundle/`, signed with `desktop/src-tauri/macos/Entitlements.plist` (Hardened Runtime with JIT/unsigned-memory entitlements required by HotSpot Java 25).

---

## 3. Application Versioning Policy

Financial System Desktop follows Semantic Versioning (`MAJOR.MINOR.PATCH`):
- **PATCH**: Bug fixes, UI polish, and security patches with no breaking schema or workflow changes.
- **MINOR**: Backward-compatible features and additive SQLite Flyway migrations.
- **MAJOR**: Breaking architecture, incompatible workflow changes, or major platform transitions.

Use the repository version script to keep `desktop/package.json`, `desktop/src-tauri/tauri.conf.json`, `desktop/src-tauri/Cargo.toml`, `frontend/package.json`, and `backend/src/main/resources/application-desktop.yml` synchronized:

```powershell
.\scripts\set-version.ps1 -Version 0.1.1
```
```bash
./scripts/set-version.sh 0.1.1
```

---

## 4. Database Migration Compatibility Policy

1. **Forward-only SQLite migrations**: Never edit or delete a released migration under `backend/src/main/resources/db/migration/sqlite/`. Add new versioned files (`V2__...`, `V3__...`).
2. **Preflight integrity gate**: Before Flyway executes on desktop startup, `SqliteMigrationPreflightConfig` runs `PRAGMA integrity_check`. If corruption is detected, startup halts safely with recovery instructions instead of mutating data.
3. **Automatic pre-migration safety backup**: Whenever an existing installation (`current != null`) has pending migrations (`pending.length > 0`), the backend runs `VACUUM INTO` to write `backups/safety-pre-migration-v<current>-<timestamp>.zip` before altering the schema.
4. **Backup version compatibility**:
   - Restoring a backup from the **same or older** schema version (`backupSchema <= currentSchema`) is supported; pending migrations run automatically on restart.
   - Restoring a backup from a **newer** schema version (`backupSchema > currentSchema`) is blocked cleanly in **Settings -> Backup & Restore** until the user updates the application.

---

## 5. Production Code Signing, Notarization & Future Signed Updates

- **Windows Authenticode**: Configure `bundle.windows.signCommand` or `certificateThumbprint` + `timestampUrl` in `desktop/src-tauri/tauri.conf.json` (or sign the `.exe` installer with `signtool.exe` in CI).
- **macOS Signing & Notarization**: `.github/workflows/desktop-release.yml` passes `APPLE_CERTIFICATE`, `APPLE_CERTIFICATE_PASSWORD`, `APPLE_SIGNING_IDENTITY`, `APPLE_ID`, `APPLE_PASSWORD`, and `APPLE_TEAM_ID` from repository secrets to Tauri's bundler so `.app` and `.dmg` artifacts are signed and notarized with Apple.
- **Signed Update Distribution (when automatic updates are introduced)**:
  - Use Tauri 2's updater plugin with an offline-held Ed25519 signing key (`TAURI_SIGNING_PRIVATE_KEY`) and embed only the public key in `tauri.conf.json`.
  - Publish signed `latest.json` manifests alongside installer binaries over HTTPS on GitHub Releases. Never download or execute unsigned update payloads.

---

## 6. Backup, Restore, Upgrade & Recovery Runbook

- **Data locations**:
  - **Windows**: `%LOCALAPPDATA%\br.com.financial.desktop\`
  - **Linux**: `~/.local/share/br.com.financial.desktop/`
  - **macOS**: `~/Library/Application Support/br.com.financial.desktop/`
- **Manual Backup**: Open **Settings -> Backup & Restore** and click **Back up to folder...** to export a timestamped `.zip` containing `financial.db` and `manifest.json` (with SHA-256 checksum, app version, schema version, and record counts).
- **Guided Restore**: Click **Restore from File...** (or **Restore** on a local backup). The app verifies the SHA-256 checksum, runs `PRAGMA integrity_check`, creates `safety-pre-restore-<timestamp>.zip`, swaps `financial.db` atomically, cleans stale `-wal`/`-shm` files, and restarts the local backend.
- **Emergency Recovery (if app cannot start)**:
  1. Exit Financial System from its system tray menu.
  2. Copy the current `database/financial.db` aside.
  3. Extract `financial.db` from a known-good `.zip` in `backups/` (such as `safety-pre-migration-*.zip` or `safety-pre-restore-*.zip`) into `database/financial.db`, removing any stale `financial.db-wal` / `financial.db-shm` files.
  4. Relaunch Financial System.

---

## 7. Troubleshooting Guide

- **"Financial System is already open"**: Another instance holds `desktop.lock`. Switch to the open window, or if a previous crash left a stale lock after rebooting, restart Windows and retry.
- **Linux launch fails with `libwebkit2gtk` error**: Install `libwebkit2gtk-4.1-0` and `libgtk-3-0` using your distribution package manager.
- **macOS Gatekeeper warning on unsigned pilot builds**: Right-click `Financial System.app` -> **Open** (or use signed/notarized release artifacts).
- **Startup diagnostics**: Expand **View Diagnostic Details** on the startup error screen or inspect `logs/backend.log` inside the application data directory (sensitive tokens and passwords are automatically redacted).
