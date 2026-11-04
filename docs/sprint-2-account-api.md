# Sprint 2 Chart of Accounts API

This document describes the backend contract for the Sprint 2 Chart of Accounts module.

## Permissions

- ADMIN can create, edit, deactivate, and reactivate accounts.
- ADMIN, MANAGER, and ACCOUNTANT can view accounts, categories, subcategories, and account event history.
- There is no account delete endpoint. Accounts are deactivated instead.

## CSRF tokens for account mutations

Unsafe methods under `/api/accounts` require a session-bound CSRF token in addition to
normal authentication/role checks. GET/HEAD/OPTIONS behavior is unchanged. Other Sprint 1
mutation endpoints are outside this account-only rollout.

1. Call `GET /api/auth/csrf` using the same session cookie (`credentials: "include"`).
   It is available before login and returns `{"token":"<token>","headerName":"X-CSRF-TOKEN"}`
   with `Cache-Control: no-store`. CORS permits only configured frontend origins.
2. Send that token as the returned header on the account write, with the same session
   cookie. Bootstrap after successful login, which rotates both the session ID and CSRF
   state. Logout/revocation destroys the session token. Tokens are not portable between sessions.
3. Missing/invalid tokens return 403 with
   `{"error":"Unable to verify this account request. Refresh the page and try again."}`.
   A valid token does not grant Administrator permissions or bypass current status checks.

The shared frontend `request` export in `frontend/js/api.js` performs a fresh token
bootstrap before each account mutation, preserves the request body/headers, and does not
cache tokens or automatically replay failed writes. Direct clients (including scripts)
must implement the same token/header flow. This works when the frontend and API have
different origins; reading the backend cookie from frontend JavaScript is not required.
Account DTO fields, successful responses, and the 404/409/500 contract are unchanged.

## Endpoints

### List, search, and filter accounts

`GET /api/accounts`

Optional query parameters:

- `q` - searches account name or account number
- `category`
- `subcategory`
- `active`
- `minBalance`
- `maxBalance`

Example:

`GET /api/accounts?q=cash&category=Asset&active=true`

### Get one account

`GET /api/accounts/{id}`

### Get categories

`GET /api/accounts/categories`

Returns the database-backed category list and any configured numbering ranges.

### Get subcategories

`GET /api/accounts/subcategories`

Optional:

`GET /api/accounts/subcategories?categoryId=1`

### Create account - ADMIN only

`POST /api/accounts`

Example body:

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

If `normalSide` or `statement` is omitted, the service uses the selected category's database default.

### Update account - ADMIN only

`PUT /api/accounts/{id}`

Uses the same body as create. This is a full account update.

### Deactivate account - ADMIN only

`PUT /api/accounts/{id}/deactivate`

The database rejects deactivation when the account balance is greater than zero.

### Reactivate account - ADMIN only

`PUT /api/accounts/{id}/reactivate`

### Account event history

`GET /api/accounts/{id}/events`

Returns CREATE, UPDATE, DEACTIVATE, and REACTIVATE events with the before/after JSON images, user information, and timestamp.

## Error responses

Account validation and operation failures retain the JSON shape:

```json
{"error": "Account not found."}
```

| Status | Meaning |
|---|---|
| 400 | Invalid request body, field value, identifier/filter format, category relationship, or prohibited positive-balance deactivation |
| 404 | Account does not exist, including account reads, event history, updates, deactivation, and reactivation |
| 409 | Account name or account number conflicts with an existing account, on create or update |
| 500 | Unexpected account database read or save failure; SQL/internal details are omitted |
| 503 | Current session cannot be validated because the user lookup is unavailable; retry later |

Examples of unchanged operation messages:

- `Account not found.`
- `An account with this account name already exists.`
- `An account with this account number already exists.`
- `Unable to save the account.`

The 404/409/500 operation statuses replace the previous generic 400 responses under
an approved contract update. Field names, error messages, routes, and successful-response
statuses remain unchanged. Spring Security continues handling access denials with 403;
its ordinary authorization-denial responses are not promised to use the account operation
JSON shape above. CSRF denials use the explicit safe JSON error described above.

## Database behavior already enforced

The PostgreSQL database is responsible for:

- unique account numbers
- case-insensitive unique account names
- positive whole-number account numbers
- positive display order
- category/subcategory integrity
- two-decimal monetary columns
- preventing deactivation when balance is greater than zero
- automatic account event logging
- before/after audit images
- changed-by user and timestamp
- report views `v_chart_of_accounts` and `v_account_event_log`

## Professor-dependent items still intentionally not hard-coded

The following remain configurable until professor clarification is received:

- exact account number starter allocation and positions
- approval of non-asset starter order values
- starter provisioning fields/target (the required 22-account list is now supplied)

No CRUD redesign should be necessary when those values are confirmed.

## Approved category prefixes and default list ordering

POST and PUT account validation require the current selected category's leading digit:
Asset 1, Liability 2, Equity 3, Revenue 4, Expense 5. This is application validation;
the database constraints have not been changed. A mismatch returns 400 with the existing
single `error` property, for example `Account number must start with 1 for Asset accounts.`
Changing category also requires a matching number. These rules use category names from
validated database relationships, not hard-coded category IDs.

GET `/api/accounts` groups Asset, Liability, Equity, Revenue, Expense, then sorts each
group by `displayOrder` and account number. Search/filter behavior and response fields
remain unchanged. This does not enforce named-account positions on arbitrary future accounts.

Initial starter allocation must use 50-point spacing, but no universal modulo-50 rule
is applied to future additions. The professor confirmed exactly ten digits; starter numbers must use
numbers from 1000000000 through 5999999999 with category prefixes. Actual starter numbers must still be reviewed; no fixed length or starter rows have been introduced. The complete 22-account
list comes from the solved problem supplied by the team; non-asset positions remain
PDF-grounded presentation proposals. The team enters accounts manually; no provisioning
script is required.

## Account-to-ledger navigation handoff (official requirement 11)

Ownership: Jay implements row clicks/ledger routing, Phoenix supports navigation data and
final integration, Jaymin supports current backend permissions/identity/error behavior.
GET `/api/accounts` returns `accountId`, `accountNumber`, and `accountName`; use stable
`accountId` to select the destination account. GET `/api/accounts/{id}` retrieves current
account details with existing read-role/session protection and 404 handling. No destination
URL is prescribed here because the frontend/ledger owner has not supplied that contract.

These existing data endpoints support account selection, not a claim that a ledger view
or transactions API exists. No ledger schema/posting endpoint or extra response fields
are justified solely for navigation. Audit event history is not ledger entries. Coordinate
and verify the destination first; implement only a demonstrated missing backend requirement.
