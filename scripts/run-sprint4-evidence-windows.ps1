# BigBuckz Sprint 4 browser evidence, Windows PowerShell 5.1/7
# Usage from repository root: powershell -ExecutionPolicy Bypass -File .\scripts\run-sprint4-evidence-windows.ps1
# This runs read-only website checks against deployed Render; it DOES NOT create financial records.
param(
    [string]$FrontendUrl = 'https://bigbuckz-frontend.onrender.com',
    [string]$ApiUrl = 'https://bigbuckz.onrender.com',
    [switch]$SkipInstall
)
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$testRoot = Join-Path $repoRoot 'tests\e2e'
$timestamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$archiveDir = Join-Path $repoRoot 'sprint4-evidence-exports'
$archive = Join-Path $archiveDir ("BigBuckz_Sprint4_Evidence_" + $timestamp + ".zip")
$processKeys = @(
    'BIGBUCKZ_SPRINT4_ADMIN_USERNAME','BIGBUCKZ_SPRINT4_ADMIN_PASSWORD',
    'BIGBUCKZ_SPRINT4_MANAGER_USERNAME','BIGBUCKZ_SPRINT4_MANAGER_PASSWORD',
    'BIGBUCKZ_SPRINT4_ACCOUNTANT_USERNAME','BIGBUCKZ_SPRINT4_ACCOUNTANT_PASSWORD',
    'BIGBUCKZ_SPRINT4_READONLY_CONFIRM','BIGBUCKZ_SPRINT4_FRONTEND_URL','BIGBUCKZ_SPRINT4_API_URL'
)
function Read-Password([string]$label) {
    $secure = Read-Host "$label password" -AsSecureString
    if ($secure.Length -eq 0) { throw "Missing $label password." }
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
}
try {
    if (!(Test-Path (Join-Path $testRoot 'package.json'))) {
        throw "Cannot find tests\e2e\package.json. Run from a complete BigBuckz checkout."
    }
    if (!(Get-Command npm -ErrorAction SilentlyContinue)) {
        throw "Node.js/npm is missing. Install Node.js LTS first, then reopen PowerShell."
    }
    if (!(Get-Command npx -ErrorAction SilentlyContinue)) {
        throw "npx is missing. Reinstall Node.js LTS."
    }
    $uriA = [uri]$FrontendUrl; $uriB = [uri]$ApiUrl
    if ($uriA.Scheme -ne 'https' -or $uriB.Scheme -ne 'https') { throw "Use HTTPS Render origins." }
    $env:BIGBUCKZ_SPRINT4_READONLY_CONFIRM = 'YES'
    $env:BIGBUCKZ_SPRINT4_FRONTEND_URL = $FrontendUrl.TrimEnd('/')
    $env:BIGBUCKZ_SPRINT4_API_URL = $ApiUrl.TrimEnd('/')
    Write-Host "Sprint 4 tests use deployed frontend: $FrontendUrl" -ForegroundColor Cyan
    Write-Host "Backend API: $ApiUrl" -ForegroundColor Cyan
    Write-Host 'These tests do not create adjusting entries, send mail, or modify accounting data.'
    foreach ($role in @('ADMIN','MANAGER','ACCOUNTANT')) {
        $username = Read-Host "$role username"
        if ([string]::IsNullOrWhiteSpace($username)) { throw "Missing $role username." }
        [Environment]::SetEnvironmentVariable("BIGBUCKZ_SPRINT4_${role}_USERNAME",$username,'Process')
        [Environment]::SetEnvironmentVariable("BIGBUCKZ_SPRINT4_${role}_PASSWORD",(Read-Password $role),'Process')
    }
    Push-Location $testRoot
    try {
        if (!$SkipInstall) {
            Write-Host 'Installing Playwright dependencies...' -ForegroundColor Cyan
            npm install --no-audit --no-fund
            if ($LASTEXITCODE -ne 0) { throw 'npm install failed.' }
            npx playwright install chromium
            if ($LASTEXITCODE -ne 0) { throw 'Chromium install failed.' }
        }
        $out = Join-Path $testRoot 'artifacts\sprint4'
        if (Test-Path $out) { Remove-Item -LiteralPath $out -Recurse -Force }
        Write-Host 'Executing all Sprint 4 read-only tests...' -ForegroundColor Cyan
        npx playwright test --config=sprint4.readonly.playwright.config.mjs
        $testExit = $LASTEXITCODE
        $summaryPath = Join-Path $testRoot 'sprint4\report-summary.mjs'
        if (Test-Path $summaryPath) { node $summaryPath }
        if (!(Test-Path $out)) { throw "No evidence folder was produced. Exit code: $testExit" }
        New-Item -ItemType Directory -Path $archiveDir -Force | Out-Null
        # Archive the full HTML, JUnit, JSON, case screenshots and failure screenshots.
        Compress-Archive -Path (Join-Path $out '*') -DestinationPath $archive -Force
        Write-Host "Saved evidence ZIP: $archive" -ForegroundColor Green
        Write-Host "Uncompressed evidence: $out" -ForegroundColor Green
        if ($testExit -ne 0) {
            Write-Warning "Some tests FAILED (exit $testExit). Review results.json and the HTML report in the ZIP."
            exit $testExit
        }
        Write-Host 'All executed tests passed.' -ForegroundColor Green
    }
    finally { Pop-Location }
}
finally {
    foreach ($key in $processKeys) {
        [Environment]::SetEnvironmentVariable($key,$null,'Process')
    }
}
