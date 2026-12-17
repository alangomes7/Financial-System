param(
    [Parameter(Mandatory = $true)]
    [string]$Version
)

$ErrorActionPreference = "Stop"

if ($Version -notmatch '^\d+\.\d+\.\d+$') {
    throw "Version must follow Semantic Versioning X.Y.Z (got '$Version')."
}

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path

function Update-JsonVersion([string]$Path) {
    $raw = Get-Content $Path -Raw
    $updated = [regex]::Replace($raw, '"version"\s*:\s*"[^"]+"', "`"version`": `"$Version`"", 1)
    Set-Content -Path $Path -Value $updated -NoNewline -Encoding UTF8
}

Update-JsonVersion (Join-Path $RepoRoot "desktop\package.json")
Update-JsonVersion (Join-Path $RepoRoot "desktop\src-tauri\tauri.conf.json")
Update-JsonVersion (Join-Path $RepoRoot "frontend\package.json")

$CargoPath = Join-Path $RepoRoot "desktop\src-tauri\Cargo.toml"
$CargoRaw = Get-Content $CargoPath -Raw
$CargoUpdated = [regex]::Replace($CargoRaw, '(?m)^version = "[^"]+"', "version = `"$Version`"", 1)
Set-Content -Path $CargoPath -Value $CargoUpdated -NoNewline -Encoding UTF8

$DesktopYmlPath = Join-Path $RepoRoot "backend\src\main\resources\application-desktop.yml"
$YmlRaw = Get-Content $DesktopYmlPath -Raw
$YmlUpdated = [regex]::Replace($YmlRaw, 'app-version:\s*\$\{APP_DESKTOP_VERSION:[^}]+\}', "app-version: `${APP_DESKTOP_VERSION:$Version}", 1)
Set-Content -Path $DesktopYmlPath -Value $YmlUpdated -NoNewline -Encoding UTF8

Write-Host "Updated desktop application version to $Version across desktop, frontend, and backend."
