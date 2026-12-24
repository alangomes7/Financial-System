param(
    [switch]$SkipMavenBuild
)

$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$BackendDir = Join-Path $RepoRoot "backend"
$ResourcesDir = Join-Path $RepoRoot "desktop\src-tauri\resources"
$BackendOutDir = Join-Path $ResourcesDir "backend"
$JreOutDir = Join-Path $ResourcesDir "jre"

if (-not $SkipMavenBuild) {
    Write-Host "Building Spring Boot backend JAR..."
    Push-Location $BackendDir
    try {
        & .\mvnw.cmd -B -DskipTests package
        if ($LASTEXITCODE -ne 0) {
            throw "Maven package failed with exit code $LASTEXITCODE"
        }
    }
    finally {
        Pop-Location
    }
}

$JarFile = Get-ChildItem -Path (Join-Path $BackendDir "target") -Filter "backend-*.jar" |
    Where-Object { $_.Name -notlike "*.original" } |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1

if (-not $JarFile) {
    throw "Could not find packaged Spring Boot JAR in $BackendDir\target"
}

New-Item -ItemType Directory -Force -Path $BackendOutDir | Out-Null
$TargetJar = Join-Path $BackendOutDir "financial-backend.jar"
Copy-Item -Path $JarFile.FullName -Destination $TargetJar -Force
Write-Host "Copied backend JAR to $TargetJar"

# Sync optional gitignored admin bootstrap config for desktop testing builds
$BootstrapOutFile = Join-Path $ResourcesDir "bootstrap.env"
$BootstrapVars = @{}
$DotEnvPath = Join-Path $RepoRoot ".env"
if (Test-Path $DotEnvPath) {
    foreach ($line in (Get-Content -Path $DotEnvPath)) {
        $trimmed = $line.Trim().TrimStart([char]0xFEFF)
        if ($trimmed -and -not $trimmed.StartsWith("#") -and $trimmed.Contains("=")) {
            $parts = $trimmed.Split("=", 2)
            $key = $parts[0].Trim()
            if ($key -in @("APP_ADMIN_BOOTSTRAP_ENABLED", "APP_ADMIN_BOOTSTRAP_NAME", "APP_ADMIN_BOOTSTRAP_EMAIL", "APP_ADMIN_BOOTSTRAP_PASSWORD")) {
                $BootstrapVars[$key] = $parts[1].Trim()
            }
        }
    }
}
foreach ($key in @("APP_ADMIN_BOOTSTRAP_ENABLED", "APP_ADMIN_BOOTSTRAP_NAME", "APP_ADMIN_BOOTSTRAP_EMAIL", "APP_ADMIN_BOOTSTRAP_PASSWORD")) {
    $envVal = [Environment]::GetEnvironmentVariable($key)
    if (-not [string]::IsNullOrWhiteSpace($envVal)) {
        $BootstrapVars[$key] = $envVal.Trim()
    }
}
if ($BootstrapVars["APP_ADMIN_BOOTSTRAP_ENABLED"] -eq "true" -and
    -not [string]::IsNullOrWhiteSpace($BootstrapVars["APP_ADMIN_BOOTSTRAP_EMAIL"]) -and
    -not [string]::IsNullOrWhiteSpace($BootstrapVars["APP_ADMIN_BOOTSTRAP_PASSWORD"])) {
    $lines = @(
        "APP_ADMIN_BOOTSTRAP_ENABLED=true"
        "APP_ADMIN_BOOTSTRAP_NAME=$($BootstrapVars['APP_ADMIN_BOOTSTRAP_NAME'])"
        "APP_ADMIN_BOOTSTRAP_EMAIL=$($BootstrapVars['APP_ADMIN_BOOTSTRAP_EMAIL'])"
        "APP_ADMIN_BOOTSTRAP_PASSWORD=$($BootstrapVars['APP_ADMIN_BOOTSTRAP_PASSWORD'])"
    )
    [System.IO.File]::WriteAllText($BootstrapOutFile, ($lines -join "`n") + "`n", (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "Prepared gitignored desktop bootstrap.env for $($BootstrapVars['APP_ADMIN_BOOTSTRAP_EMAIL'])"
} elseif (Test-Path $BootstrapOutFile) {
    Remove-Item -Path $BootstrapOutFile -Force
    Write-Host "Removed stale desktop bootstrap.env"
}

$JlinkCmd = Get-Command jlink -ErrorAction SilentlyContinue
if (-not $JlinkCmd -and $env:JAVA_HOME) {
    $Candidate = Join-Path $env:JAVA_HOME "bin\jlink.exe"
    if (Test-Path $Candidate) {
        $JlinkCmd = Get-Command $Candidate
    }
}
if (-not $JlinkCmd) {
    throw "jlink not found in PATH or JAVA_HOME"
}

if (Test-Path $JreOutDir) {
    Remove-Item -Path $JreOutDir -Recurse -Force
}

$Modules = @(
    "java.base",
    "java.compiler",
    "java.desktop",
    "java.instrument",
    "java.logging",
    "java.management",
    "java.naming",
    "java.net.http",
    "java.prefs",
    "java.rmi",
    "java.scripting",
    "java.security.jgss",
    "java.security.sasl",
    "java.sql",
    "java.transaction.xa",
    "java.xml",
    "jdk.crypto.ec",
    "jdk.crypto.cryptoki",
    "jdk.crypto.mscapi",
    "jdk.management",
    "jdk.unsupported",
    "jdk.zipfs"
) -join ","

Write-Host "Generating bundled Java 25 runtime image via jlink..."
& $JlinkCmd.Source `
    --add-modules $Modules `
    --strip-debug `
    --no-man-pages `
    --no-header-files `
    --compress=zip-6 `
    --output $JreOutDir

if ($LASTEXITCODE -ne 0) {
    throw "jlink failed with exit code $LASTEXITCODE"
}

Write-Host "Bundled Java runtime ready at $JreOutDir"
