$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$FrontendDir = Join-Path $RepoRoot "frontend"
$OutIndex = Join-Path $FrontendDir "out\index.html"

Write-Host "Building Next.js static desktop export..."
Push-Location $FrontendDir
try {
    $env:NEXT_DESKTOP_EXPORT = "true"
    & npm run build:desktop
    if ($LASTEXITCODE -ne 0) {
        throw "Frontend static export build failed with exit code $LASTEXITCODE"
    }
}
finally {
    Remove-Item Env:NEXT_DESKTOP_EXPORT -ErrorAction SilentlyContinue
    Pop-Location
}

if (-not (Test-Path $OutIndex)) {
    throw "Expected static export entry point not found at $OutIndex"
}

Write-Host "Static frontend export ready at $(Join-Path $FrontendDir 'out')"
