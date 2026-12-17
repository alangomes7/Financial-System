param(
    [switch]$DebugBuild
)

$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$DesktopDir = Join-Path $RepoRoot "desktop"

& (Join-Path $PSScriptRoot "build-frontend.ps1")
& (Join-Path $PSScriptRoot "build-backend.ps1")

if (-not (Get-Command cargo -ErrorAction SilentlyContinue)) {
    $CargoBin = Join-Path $env:USERPROFILE ".cargo\bin"
    if (Test-Path $CargoBin) {
        $env:PATH = "$CargoBin;$env:PATH"
    }
}

Write-Host "Building Tauri 2 desktop application..."
Push-Location $DesktopDir
try {
    if ($DebugBuild) {
        & npm run build:debug
    }
    else {
        & npm run tauri -- build --bundles nsis
    }
    if ($LASTEXITCODE -ne 0) {
        throw "Tauri build failed with exit code $LASTEXITCODE"
    }
}
finally {
    Pop-Location
}
