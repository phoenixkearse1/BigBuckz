# Jaymin Sprint 2 Backend Handoff

This is the pickup guide for the BigBuckz Sprint 2 Chart of Accounts backend.

## What is already completed

Phoenix completed the database foundation and the first backend CRUD layer.

Already in `main`:

- PostgreSQL Chart of Accounts tables
- account categories and subcategories
- account event-log table
- duplicate account number protection
- case-insensitive duplicate account name protection
- positive whole-number account numbers
- two-decimal monetary columns
- category/subcategory integrity
- account deactivation protection when balance is greater than zero
- automatic CREATE / UPDATE / DEACTIVATE / REACTIVATE event logging
- before/after JSON audit images
- user/timestamp tracking
- Chart of Accounts report view
- Account Event Log report view
- Spring Boot CRUD endpoints
- account search/filter support
- ADMIN-only account mutations
- authenticated account read access for ADMIN / MANAGER / ACCOUNTANT

The exact account-number ranges, final display-order convention, and required starter Chart of Accounts are intentionally waiting on professor clarification.

## 1. Start from current main

Do not continue from an old Sprint 1 branch.

```powershell
cd C:\Users\<your-user>\BigBuckz
git checkout main
git pull origin main
git checkout -b feature/sprint2-<your-task>
```

Check:

```powershell
git branch --show-current
git status
```

## 2. Important files

Controller:

```text
backend/src/main/java/com/bigbuckz/controller/AccountController.java
```

Service:

```text
backend/src/main/java/com/bigbuckz/service/AccountService.java
```

DTOs:

```text
backend/src/main/java/com/bigbuckz/dto/AccountRequest.java
backend/src/main/java/com/bigbuckz/dto/AccountResponse.java
backend/src/main/java/com/bigbuckz/dto/AccountEventResponse.java
```

Security:

```text
backend/src/main/java/com/bigbuckz/config/SecurityConfig.java
```

Current behavior:

- GET account endpoints: authenticated ADMIN / MANAGER / ACCOUNTANT
- POST account endpoints: ADMIN only
- PUT account endpoints: ADMIN only

Database setup:

```text
database/sprint2_chart_of_accounts.sql
```

API contract:

```text
docs/sprint-2-account-api.md
```

## 3. Local environment

Use the same shared Supabase database already used by Sprint 1.

```powershell
$env:BIGBUCKZ_DB_URL="jdbc:postgresql://<database-host>:5432/postgres"
$env:BIGBUCKZ_DB_USERNAME="<database-username>"
$env:BIGBUCKZ_DB_PASSWORD="<database-password>"
$env:SUPABASE_URL="https://<project-ref>.supabase.co"
$env:SUPABASE_SERVICE_ROLE_KEY="<backend-only-service-role-key>"
$env:SUPABASE_PROFILE_BUCKET="profile-images"
$env:BIGBUCKZ_CORS_ORIGINS="http://localhost:5500,http://127.0.0.1:5500"
$env:SESSION_COOKIE_SAME_SITE="lax"
$env:SESSION_COOKIE_SECURE="false"
```

Do not commit real credentials. If the direct Supabase host fails locally, use the approved Supabase Session Pooler connection instead.

## 4. Build and start the backend

```powershell
cd C:\Users\<your-user>\BigBuckz\backend
.\mvnw.cmd clean test
```

Expected:

```text
BUILD SUCCESS
```

Then:

```powershell
.\mvnw.cmd spring-boot:run
```

Expected base URL:

```text
http://localhost:8080
```

## 5. Sprint 2 API

Read/search/filter:

```http
GET /api/accounts
```

Optional query parameters: `q`, `category`, `subcategory`, `active`, `minBalance`, `maxBalance`.

Examples:

```text
GET /api/accounts?q=cash
GET /api/accounts?category=Asset
GET /api/accounts?active=true
GET /api/accounts?minBalance=100&maxBalance=5000
```

Other reads:

```text
GET /api/accounts/{id}
GET /api/accounts/categories
GET /api/accounts/subcategories
GET /api/accounts/subcategories?categoryId=1
GET /api/accounts/{id}/events
```

ADMIN-only mutations:

```text
POST /api/accounts
PUT /api/accounts/{id}
PUT /api/accounts/{id}/deactivate
PUT /api/accounts/{id}/reactivate
```

There is intentionally no DELETE endpoint.

Example create/update body:

```json
{
  "accountName": "Cash",
  "accountNumber": 1000,
  "accountDescription": "Primary operating cash account",
  "normalSide": "DEBIT",
  "categoryId": 1,
  "subcategoryId": 1,
  "initialBalance": 0.00,
  "debit": 0.00,
  "credit": 0.00,
  "balance": 0.00,
  "displayOrder": 1,
  "statement": "BS",
  "comment": "Primary cash account"
}
```

## 6. Authentication during API testing

BigBuckz uses the existing Sprint 1 session login.

```http
POST /api/auth/login
```

Body:

```json
{
  "username": "<test-admin-username>",
  "password": "<test-admin-password>"
}
```

Keep the returned JSESSIONID cookie for later requests.

The included PowerShell smoke test handles the session automatically:

```text
tests/sprint2_account_api_smoke.ps1
```

## 7. Database objects to know

Tables:

```text
account_categories
account_subcategories
accounts
account_event_log
```

Views:

```text
v_chart_of_accounts
v_account_event_log
```

The Java CRUD service writes to `accounts`. Database triggers automatically write account history into `account_event_log`.

## 8. Rules already enforced

The database already enforces:

- account number uniqueness
- account name uniqueness ignoring capitalization
- positive account number
- positive display order
- valid category/subcategory combinations
- nonnegative debit
- nonnegative credit
- no deactivation when balance is greater than zero

The database also automatically maintains updated timestamps, deactivation metadata, event type, before/after images, changed-by user, and event timestamps.

## 9. What Jaymin should pick up next

1. Pull current `main`.
2. Run `.\mvnw.cmd clean test`.
3. Start the backend against Supabase.
4. Run the Sprint 2 API smoke-test script.
5. Review `AccountController` and `AccountService`.
6. Confirm Manager and Accountant can GET account data.
7. Confirm Manager and Accountant receive 403 for POST/PUT account mutations.
8. Coordinate with Jay on frontend field names and response structure.
9. Add missing backend behavior found during integration.
10. Add automated account endpoint/service tests where practical.
11. Do not hard-code professor-dependent account-number ranges yet.
12. Open a PR from a feature branch after full local testing.

## 10. Professor-dependent items still pending

Do not lock these values into Java or SQL until the professor replies:

- exact account-number starting values/ranges
- exact account display-order convention
- whether a specific starter Chart of Accounts list is required

## 11. Minimum handoff test checklist

```text
[ ] Maven clean test = BUILD SUCCESS
[ ] Backend starts against Supabase
[ ] ADMIN login works
[ ] GET /api/accounts returns successfully
[ ] GET /api/accounts/categories returns categories
[ ] GET /api/accounts/subcategories returns subcategories
[ ] ADMIN can create a temporary account
[ ] duplicate account number is rejected
[ ] duplicate account name is rejected
[ ] ADMIN can edit the temporary account
[ ] event history contains CREATE and UPDATE
[ ] zero-balance account can deactivate
[ ] positive-balance account cannot deactivate
[ ] account can reactivate
[ ] MANAGER can view accounts
[ ] MANAGER cannot POST/PUT accounts
[ ] ACCOUNTANT can view accounts
[ ] ACCOUNTANT cannot POST/PUT accounts
[ ] temporary test account/event rows are cleaned up
[ ] no secrets are committed
```

## 12. If something breaks

Check in this order:

1. Current Git branch and `git status`.
2. Environment variables in the current PowerShell session.
3. Supabase connectivity.
4. Backend console for the first exception.
5. API response body.
6. Direct Supabase rows.
7. `account_event_log`.
8. `docs/sprint-2-account-api.md`.

Avoid changing table names or endpoint contracts casually because the frontend can depend on them.
