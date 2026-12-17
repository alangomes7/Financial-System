$ErrorActionPreference = "Stop"

$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$JavaExe = Join-Path $RepoRoot "desktop\src-tauri\resources\jre\bin\java.exe"
$BackendJar = Join-Path $RepoRoot "desktop\src-tauri\resources\backend\financial-backend.jar"

if (-not (Test-Path $JavaExe)) {
    throw "Bundled JRE not found at $JavaExe. Run .\scripts\build-backend.ps1 first."
}
if (-not (Test-Path $BackendJar)) {
    throw "Bundled backend JAR not found at $BackendJar. Run .\scripts\build-backend.ps1 first."
}

$TempDir = Join-Path $env:TEMP ("financial-smoke-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Force -Path $TempDir | Out-Null
$DbPath = Join-Path $TempDir "database\financial.db"
$BackupsDir = Join-Path $TempDir "backups"
$StdoutLog = Join-Path $TempDir "stdout.log"
$StderrLog = Join-Path $TempDir "stderr.log"

$Listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, 0)
$Listener.Start()
$Port = $Listener.LocalEndpoint.Port
$Listener.Stop()

$ApiToken = [guid]::NewGuid().ToString("N") + [guid]::NewGuid().ToString("N")
$BaseUrl = "http://127.0.0.1:$Port"

$OrigEnv = @{
    SPRING_PROFILES_ACTIVE     = $env:SPRING_PROFILES_ACTIVE
    SERVER_ADDRESS             = $env:SERVER_ADDRESS
    SERVER_PORT                = $env:SERVER_PORT
    APP_DESKTOP_DB_PATH        = $env:APP_DESKTOP_DB_PATH
    APP_DESKTOP_BACKUPS_DIR    = $env:APP_DESKTOP_BACKUPS_DIR
    APP_DESKTOP_API_TOKEN      = $env:APP_DESKTOP_API_TOKEN
    APP_AUTH_JWT_SECRET        = $env:APP_AUTH_JWT_SECRET
    APP_WHATSAPP_ENCRYPTION_KEY = $env:APP_WHATSAPP_ENCRYPTION_KEY
}

$env:SPRING_PROFILES_ACTIVE = "desktop"
$env:SERVER_ADDRESS = "127.0.0.1"
$env:SERVER_PORT = "$Port"
$env:APP_DESKTOP_DB_PATH = $DbPath
$env:APP_DESKTOP_BACKUPS_DIR = $BackupsDir
$env:APP_DESKTOP_API_TOKEN = $ApiToken
$env:APP_AUTH_JWT_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
$env:APP_WHATSAPP_ENCRYPTION_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="

function Get-HttpStatus([string]$Method, [string]$Url, [hashtable]$Headers, [string]$Body) {
    try {
        $params = @{
            Method          = $Method
            Uri             = $Url
            UseBasicParsing = $true
            TimeoutSec      = 5
        }
        if ($Headers) { $params.Headers = $Headers }
        if ($Body) {
            $params.ContentType = "application/json"
            $params.Body = $Body
        }
        $resp = Invoke-WebRequest @params
        return [int]$resp.StatusCode
    }
    catch {
        if ($_.Exception.Response) {
            return [int]$_.Exception.Response.StatusCode
        }
        throw
    }
}

$Proc = Start-Process -FilePath $JavaExe `
    -ArgumentList "--enable-native-access=ALL-UNNAMED -Xms64m -Xmx512m -jar `"$BackendJar`"" `
    -WindowStyle Hidden `
    -RedirectStandardOutput $StdoutLog `
    -RedirectStandardError $StderrLog `
    -PassThru

try {
    Write-Host "Waiting for bundled desktop backend on $BaseUrl ..."
    $Healthy = $false
    for ($i = 0; $i -lt 90; $i++) {
        if ($Proc.HasExited) {
            $ErrTail = if (Test-Path $StderrLog) { Get-Content $StderrLog -Tail 30 -Raw } else { "" }
            $OutTail = if (Test-Path $StdoutLog) { Get-Content $StdoutLog -Tail 30 -Raw } else { "" }
            throw "Bundled backend exited early ($($Proc.ExitCode)):`n$ErrTail`n$OutTail"
        }
        try {
            $Health = Invoke-RestMethod -Uri "$BaseUrl/actuator/health" -TimeoutSec 2
            if ($Health.status -eq "UP") {
                $Healthy = $true
                break
            }
        }
        catch {
            Start-Sleep -Milliseconds 500
        }
    }
    if (-not $Healthy) {
        throw "Timed out waiting for /actuator/health"
    }

    $DesktopHeaders = @{ "X-Desktop-Token" = $ApiToken }

    # 1. Token enforcement & desktop status
    $UnauthCode = Get-HttpStatus "GET" "$BaseUrl/api/desktop/status" $null $null
    if ($UnauthCode -ne 401) { throw "Expected 401 without X-Desktop-Token, got $UnauthCode" }

    $Status = Invoke-RestMethod -Uri "$BaseUrl/api/desktop/status" -Headers $DesktopHeaders -TimeoutSec 3
    if ($Status.edition -ne "DESKTOP" -or $Status.database -ne "SQLITE") {
        throw "Unexpected /api/desktop/status response: $($Status | ConvertTo-Json -Compress)"
    }

    # 2. First-run setup flow
    $SetupBefore = Invoke-RestMethod -Uri "$BaseUrl/api/desktop/setup/status" -Headers $DesktopHeaders -TimeoutSec 3
    if ($SetupBefore.initialized -ne $false) {
        throw "Expected initialized=false before setup"
    }

    $InitBody = @{
        taxIdentifier   = "11222333000181"
        name            = "Smoke Test Store"
        email           = "store@smoke.local"
        accountEmail    = "owner@smoke.local"
        accountPassword = "SmokePassword123!"
        timezone        = "America/Sao_Paulo"
    } | ConvertTo-Json

    $Auth = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/desktop/setup/initialize" -Headers $DesktopHeaders -ContentType "application/json" -Body $InitBody -TimeoutSec 5
    if (-not $Auth.accessToken) {
        throw "Expected accessToken from first-run initialize"
    }

    $SetupAfter = Invoke-RestMethod -Uri "$BaseUrl/api/desktop/setup/status" -Headers $DesktopHeaders -TimeoutSec 3
    if ($SetupAfter.initialized -ne $true) {
        throw "Expected initialized=true after setup"
    }

    $DupCode = Get-HttpStatus "POST" "$BaseUrl/api/desktop/setup/initialize" $DesktopHeaders $InitBody
    if ($DupCode -ne 409) { throw "Expected 409 on duplicate initialize, got $DupCode" }

    # 3. Backup creation & inspection
    $AuthHeaders = @{
        "X-Desktop-Token" = $ApiToken
        "Authorization"   = "Bearer $($Auth.accessToken)"
    }

    $Backup = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/desktop/backups" -Headers $AuthHeaders -ContentType "application/json" -Body "{}" -TimeoutSec 10
    if (-not (Test-Path $Backup.filePath)) {
        throw "Expected backup zip at $($Backup.filePath)"
    }

    $InspectBody = @{ filePath = $Backup.filePath } | ConvertTo-Json
    $Inspected = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/desktop/backups/inspect" -Headers $AuthHeaders -ContentType "application/json" -Body $InspectBody -TimeoutSec 10
    if ($Inspected.compatible -ne $true) {
        throw "Expected backup inspection compatible=true"
    }

    # 4. Graceful shutdown
    $ShutdownCode = Get-HttpStatus "POST" "$BaseUrl/api/desktop/shutdown" $DesktopHeaders $null
    if ($ShutdownCode -ne 202) { throw "Expected 202 from /api/desktop/shutdown, got $ShutdownCode" }

    if (-not $Proc.WaitForExit(15000)) {
        throw "Bundled backend did not shut down within 15s"
    }

    Write-Host "DESKTOP_SMOKE_PASS port=$Port backup=$($Backup.fileName) schema=v$($Inspected.schemaVersion)"
}
finally {
    if (-not $Proc.HasExited) {
        Stop-Process -Id $Proc.Id -Force -ErrorAction SilentlyContinue
    }
    foreach ($kv in $OrigEnv.GetEnumerator()) {
        if ($null -eq $kv.Value) {
            Remove-Item "Env:$($kv.Key)" -ErrorAction SilentlyContinue
        }
        else {
            Set-Item "Env:$($kv.Key)" $kv.Value
        }
    }
    Remove-Item -Recurse -Force -ErrorAction SilentlyContinue $TempDir
}
