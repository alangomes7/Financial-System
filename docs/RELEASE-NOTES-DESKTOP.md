# Financial System Desktop --- Release Notes

## v0.1.1

- Persist final unit prices per reservation item and use the persisted values in reservation details and PDFs.
- Automatically migrate existing SQLite databases with Flyway SQLite V22; PostgreSQL deployments use Flyway PostgreSQL V35.
- Avoid delaying navigation after creating a sale or reservation while unrelated lists are reloaded.
- Detect the bundled Java database process during Windows installation and explain how to fully exit before updating.
- Let users uninstall while keeping local business data for reuse after reinstall.

## v0.1.0 --- Initial Release

## Highlights
- **Offline-first desktop edition**: Runs the full Next.js + Spring Boot financial management suite locally using an embedded SQLite database and bundled Java 25 runtime (no Node.js, Java, PostgreSQL, or Docker required).
- **First-run setup wizard**: Guides new installations through company and login account creation on first launch with zero manual ports or database configuration.
- **Core workflows available offline**: Customers, products, inventory stock movements, sales, installments, partial/full payments, financial dashboards/reports, printable PDF/receipt downloads, and external reminders.
- **SQLite-safe backup & restore**: Create verified `.zip` backups (`VACUUM INTO` + SHA-256 manifest) from **Settings -> Backup & Restore**, and restore safely with automatic pre-restore safety backups and pre-migration integrity checks.
- **Safe uninstallation & upgrades**: Upgrades preserve your local database automatically; the Windows uninstaller preserves business data unless explicitly confirmed for deletion.

## Supported Platforms (v0.1.0)
- **Windows**: `x86_64` (Windows 10 1809+ / Windows 11, NSIS installer)
- **Linux**: `x86_64` (`.deb` and `.AppImage`, requires WebKitGTK 4.1 & GTK 3)
- **macOS**: Apple Silicon (`aarch64`) and Intel (`x86_64`), macOS 11.0+ (`.dmg` / `.app`)

## Known Scope Boundaries
- Each computer maintains an independent local database (no cloud sync or LAN database sharing).
- WhatsApp Cloud API delivery requires an internet connection and connected Meta credentials; offline installations default automatic reminders to the `EXTERNAL` channel.
- Automatic scheduled reminders run only while the desktop application is open.
