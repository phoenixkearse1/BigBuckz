param(
    [string]$BaseUrl = "http://localhost:8080",
    [string]$Username = $env:BIGBUCKZ_TEST_ADMIN_USERNAME,
    [string]$Password = $env:BIGBUCKZ_TEST_ADMIN_PASSWORD
)

# Writes records: use only an explicitly approved isolated target and fixture lifecycle.
# Revisit the number fixture after the required digit count/allocation policy is confirmed.
$ErrorActionPreference = "Stop"

function Get-AccountCsrfHeaders {
    $csrf = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/auth/csrf" -WebSession $BigBuckzSession
    if ([string]::IsNullOrWhiteSpace([string]$csrf.token) -or [string]::IsNullOrWhiteSpace([string]$csrf.headerName)) {
        throw "Unable to prepare the account request: CSRF bootstrap returned no token/header."
    }
    $headers = @{}
    $headers[[string]$csrf.headerName] = [string]$csrf.token
    return $headers
}

if ([string]::IsNullOrWhiteSpace($Username) -or [string]::IsNullOrWhiteSpace($Password)) {
    throw "Set BIGBUCKZ_TEST_ADMIN_USERNAME and BIGBUCKZ_TEST_ADMIN_PASSWORD, or pass -Username and -Password."
}

$timestamp = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$testName = "SMOKE Cash $timestamp"
$testNumber = 900000 + [int]($timestamp % 90000)

Write-Host "BigBuckz Sprint 2 Account API smoke test"
Write-Host "Base URL: $BaseUrl"

$loginBody = @{
    username = $Username
    password = $Password
} | ConvertTo-Json

Write-Host "1. Logging in as ADMIN..."
$login = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/auth/login" -ContentType "application/json" -Body $loginBody -SessionVariable BigBuckzSession

if ($login.role -ne "ADMIN") {
    throw "Smoke test requires an ADMIN account. Logged-in role: $($login.role)"
}

Write-Host "2. Loading account categories..."
$categories = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/accounts/categories" -WebSession $BigBuckzSession

$asset = $categories | Where-Object { $_.category_name -eq "Asset" } | Select-Object -First 1
if (-not $asset) {
    throw "Asset category was not found."
}

Write-Host "3. Loading Asset subcategories..."
$subcategories = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/accounts/subcategories?categoryId=$($asset.id)" -WebSession $BigBuckzSession

$subcategory = $subcategories | Select-Object -First 1
if (-not $subcategory) {
    throw "No subcategory was found for Asset."
}

$body = @{
    accountName = $testName
    accountNumber = $testNumber
    accountDescription = "Temporary Sprint 2 API smoke-test account"
    normalSide = "DEBIT"
    categoryId = [int]$asset.id
    subcategoryId = [int]$subcategory.id
    initialBalance = 0.00
    debit = 0.00
    credit = 0.00
    balance = 0.00
    displayOrder = 999
    statement = "BS"
    comment = "Temporary smoke test"
} | ConvertTo-Json

$accountId = $null

try {
    Write-Host "4. Creating temporary account $testNumber..."
    $created = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/accounts" -ContentType "application/json" -Body $body -WebSession $BigBuckzSession -Headers (Get-AccountCsrfHeaders)

    $accountId = $created.accountId

    if (-not $accountId) {
        throw "Create account did not return accountId."
    }

    Write-Host "5. Reading account..."
    $read = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/accounts/$accountId" -WebSession $BigBuckzSession

    if ($read.accountNumber -ne $testNumber) {
        throw "Read account did not return expected account number."
    }

    Write-Host "6. Searching account..."
    $search = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/accounts?q=$testNumber" -WebSession $BigBuckzSession

    if (($search | Measure-Object).Count -lt 1) {
        throw "Account search returned no results."
    }

    Write-Host "7. Updating account..."
    $updateObject = $body | ConvertFrom-Json
    $updateObject.accountDescription = "Updated by Sprint 2 smoke test"
    $updateObject.comment = "Smoke test update confirmed"
    $updateBody = $updateObject | ConvertTo-Json

    $updated = Invoke-RestMethod -Method Put -Uri "$BaseUrl/api/accounts/$accountId" -ContentType "application/json" -Body $updateBody -WebSession $BigBuckzSession -Headers (Get-AccountCsrfHeaders)

    Write-Host "8. Checking event history..."
    $events = Invoke-RestMethod -Method Get -Uri "$BaseUrl/api/accounts/$accountId/events" -WebSession $BigBuckzSession

    $eventTypes = @($events | ForEach-Object { $_.eventType })

    if ($eventTypes -notcontains "CREATE") {
        throw "CREATE event was not found."
    }

    if ($eventTypes -notcontains "UPDATE") {
        throw "UPDATE event was not found."
    }

    Write-Host "9. Deactivating zero-balance account..."
    $deactivated = Invoke-RestMethod -Method Put -Uri "$BaseUrl/api/accounts/$accountId/deactivate" -WebSession $BigBuckzSession -Headers (Get-AccountCsrfHeaders)

    if ($deactivated.active -ne $false) {
        throw "Account did not deactivate."
    }

    Write-Host "10. Reactivating account..."
    $reactivated = Invoke-RestMethod -Method Put -Uri "$BaseUrl/api/accounts/$accountId/reactivate" -WebSession $BigBuckzSession -Headers (Get-AccountCsrfHeaders)

    if ($reactivated.active -ne $true) {
        throw "Account did not reactivate."
    }

    Write-Host ""
    Write-Host "SMOKE TEST PASSED"
    Write-Host "Temporary account ID: $accountId"
    Write-Host ""
    Write-Host "IMPORTANT: The API intentionally has no DELETE endpoint."
    Write-Host "Follow the approved isolated test-database fixture lifecycle; do not delete shared data."
}
catch {
    Write-Host ""
    Write-Host "SMOKE TEST FAILED"
    if ($accountId) {
        Write-Host "A temporary account may remain in Supabase. Account ID: $accountId"
    }
    throw
}
