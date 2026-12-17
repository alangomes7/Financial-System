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
