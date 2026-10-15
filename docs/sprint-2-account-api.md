# Sprint 2 Chart of Accounts API

This document describes the backend contract for the Sprint 2 Chart of Accounts module.

## Permissions

- ADMIN can create, edit, deactivate, and reactivate accounts.
- ADMIN, MANAGER, and ACCOUNTANT can view accounts, categories, subcategories, and account event history.
- There is no account delete endpoint. Accounts are deactivated instead.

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

- exact account number starting values/ranges
- exact display-order convention
- required starter Chart of Accounts list

No CRUD redesign should be necessary when those values are confirmed.
